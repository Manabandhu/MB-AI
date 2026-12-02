package com.manabandhu.backend.events;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.manabandhu.backend.auth.Actor;
import com.manabandhu.backend.common.Paging;
import com.manabandhu.backend.notifications.Notification;
import com.manabandhu.backend.notifications.NotificationPublisher;

@Service
public class EventsService {

    private final EventRepository eventRepository;
    private final EventAttendanceRepository attendanceRepository;
    private final EventCategoryRepository categoryRepository;

    private final NotificationPublisher notifications;

    EventsService(EventRepository eventRepository, EventAttendanceRepository attendanceRepository,
                  EventCategoryRepository categoryRepository, NotificationPublisher notifications) {
        this.notifications = notifications;
        this.eventRepository = eventRepository;
        this.attendanceRepository = attendanceRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public Page<Event> findAll(Pageable pageable) {
        return eventRepository.findByStatusOrderByStartAtAsc("published", pageable);
    }

    @Transactional(readOnly = true)
    public Page<Event> findUpcoming(String q, Pageable pageable) {
        return eventRepository.searchUpcoming("published", Instant.now(),
                q == null || q.isBlank() ? "" : q, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Event> search(String q, Pageable pageable) {
        return eventRepository.searchPublished("published", q, pageable);
    }

    /** RSVP statuses, stored lowercase. "saved" is a bookmark without a commitment to attend. */
    static final java.util.Set<String> ATTENDANCE_STATUSES = java.util.Set.of("going", "interested", "maybe", "saved", "not_going");
    /** Statuses that keep an event on the caller's saved list. */
    static final List<String> SAVED_STATUSES = List.of("going", "interested", "maybe", "saved");

    /** Events the caller has RSVPed to or bookmarked; never anyone else's. */
    @Transactional(readOnly = true)
    public List<Event> findSaved(Actor actor) {
        return eventRepository.findSavedByUser(actor.id(), SAVED_STATUSES,
                Paging.firstPage());
    }

    /** Parses an ISO-8601 instant from client input; malformed values are a 400, not a 500. */
    public static java.time.Instant parseInstant(String value, String field) {
        try {
            return java.time.Instant.parse(value.trim());
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    field + " must be an ISO-8601 timestamp such as 2026-11-01T18:00:00Z");
        }
    }

    @Transactional(readOnly = true)
    public List<Event> findMyEvents(UUID organizerId) {
        return eventRepository.findByOrganizerIdOrderByCreatedAtDesc(organizerId);
    }

    @Transactional(readOnly = true)
    public Optional<Event> findById(UUID id) {
        return eventRepository.findById(id);
    }

    @Transactional
    public Event create(UUID organizerId, String title, String description, String location, java.math.BigDecimal latitude,
                        java.math.BigDecimal longitude, java.time.Instant startAt, java.time.Instant endAt,
                        UUID categoryId) {
        if (!endAt.isAfter(startAt)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "endAt must be after startAt");
        }
        return eventRepository.save(new Event(organizerId, title, description, location, latitude, longitude,
                startAt, endAt, categoryId, "published"));
    }

    @Transactional
    public EventAttendance attend(UUID eventId, UUID userId, String rawStatus) {
        var status = rawStatus == null ? "" : rawStatus.trim().toLowerCase(java.util.Locale.ROOT);
        if (!ATTENDANCE_STATUSES.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Status must be one of going, interested, maybe, saved, not_going");
        }
        var event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        // One attendance row per user and event: re-RSVPs update the existing row.
        var existing = attendanceRepository.findByEventIdAndUserId(eventId, userId);
        var unchanged = existing.map(a -> status.equalsIgnoreCase(a.getStatus())).orElse(false);
        if (!unchanged && (status.equals("going") || status.equals("interested"))) {
            notifications.publish(event.getOrganizerId(), userId, Notification.NotificationType.EVENT,
                    "New RSVP", "Someone is " + status + " for \"" + event.getTitle() + "\".", "/events/" + eventId);
        }
        if (existing.isPresent()) {
            existing.get().setStatus(status);
            return attendanceRepository.save(existing.get());
        }
        return attendanceRepository.save(new EventAttendance(eventId, userId, status));
    }

    @Transactional(readOnly = true)
    public List<EventCategory> findCategories() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public List<EventAttendance> findAttendance(UUID eventId) {
        return attendanceRepository.findByEventIdOrderByCreatedAtDesc(eventId);
    }

    /** The organizer and admins see the full guest list; everyone else sees only their own RSVP. */
    @Transactional(readOnly = true)
    public List<EventAttendance> attendanceFor(Actor actor, UUID eventId) {
        var event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (actor.admin() || actor.is(event.getOrganizerId())) {
            return attendanceRepository.findByEventIdOrderByCreatedAtDesc(eventId);
        }
        return attendanceRepository.findByEventIdAndUserId(eventId, actor.id()).map(List::of).orElse(List.of());
    }
}

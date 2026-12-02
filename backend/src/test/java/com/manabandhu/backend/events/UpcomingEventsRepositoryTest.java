package com.manabandhu.backend.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class UpcomingEventsRepositoryTest {
    private static final Instant CUTOFF = Instant.parse("2026-12-01T18:00:00Z");

    @Autowired
    private EventRepository events;

    @Autowired
    private EventCategoryRepository categories;

    @Test
    void filtersEndedEventsBeforePagingAndKeepsInProgressEvents() {
        var categoryId = categories.save(new EventCategory("Community", null)).getId();
        var organizerId = UUID.randomUUID();
        events.saveAllAndFlush(List.of(
                event(organizerId, categoryId, "Older", "Past", -7200, -3600, "published"),
                event(organizerId, categoryId, "Past", "Past", -3600, -60, "published"),
                event(organizerId, categoryId, "Future", "Dallas", 7200, 10800, "published"),
                event(organizerId, categoryId, "Active", "Irving", -60, 60, "published"),
                event(organizerId, categoryId, "Soon", "Irving", 120, 240, "published"),
                event(organizerId, categoryId, "Draft", "Irving", 60, 120, "draft")));

        var firstPage = PageRequest.of(0, 2);
        var unfiltered = events.findByStatusOrderByStartAtAsc("published", firstPage);
        assertThat(unfiltered.getContent()).extracting(Event::getTitle).containsExactly("Older", "Past");

        var upcoming = events.searchUpcoming("published", CUTOFF, "", firstPage);
        assertThat(upcoming.getContent()).extracting(Event::getTitle).containsExactly("Active", "Soon");
        assertThat(upcoming.getTotalElements()).isEqualTo(3);
        assertThat(events.searchUpcoming("published", CUTOFF, "", upcoming.nextPageable()).getContent())
                .extracting(Event::getTitle).containsExactly("Future");
        assertThat(events.searchUpcoming("published", CUTOFF, "dallas", firstPage).getContent())
                .extracting(Event::getTitle).containsExactly("Future");
    }

    private Event event(UUID organizerId, UUID categoryId, String title, String location,
                        long startOffsetSeconds, long endOffsetSeconds, String status) {
        return new Event(organizerId, title, null, location, null, null,
                CUTOFF.plusSeconds(startOffsetSeconds), CUTOFF.plusSeconds(endOffsetSeconds),
                categoryId, status);
    }
}

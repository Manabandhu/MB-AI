package com.manabandhu.backend.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EventRepository extends JpaRepository<Event, UUID> {
    List<Event> findByStatusOrderByStartAtAsc(String status);

    @org.springframework.data.jpa.repository.Query("""
            SELECT e FROM Event e WHERE e.id IN (
                SELECT a.eventId FROM EventAttendance a WHERE a.userId = :userId AND lower(a.status) IN :statuses)
            ORDER BY e.startAt ASC""")
    List<Event> findSavedByUser(@org.springframework.data.repository.query.Param("userId") UUID userId,
                                @org.springframework.data.repository.query.Param("statuses") java.util.Collection<String> statuses,
                                Pageable page);

    List<Event> findByOrganizerIdOrderByCreatedAtDesc(UUID organizerId);

    Page<Event> findByStatusOrderByStartAtAsc(String status, Pageable pageable);

    @Query("""
            SELECT e FROM Event e
            WHERE e.status = :status AND e.endAt >= :cutoff
            AND (:query = '' OR LOWER(e.title) LIKE LOWER(CONCAT('%', :query, '%'))
                 OR LOWER(e.location) LIKE LOWER(CONCAT('%', :query, '%')))
            ORDER BY e.startAt ASC, e.id ASC
            """)
    Page<Event> searchUpcoming(@Param("status") String status, @Param("cutoff") Instant cutoff,
                               @Param("query") String query, Pageable pageable);

    @Query("SELECT e FROM Event e WHERE e.status = :status AND (LOWER(e.title) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(e.location) LIKE LOWER(CONCAT('%', :query, '%')))")
    Page<Event> searchPublished(@Param("status") String status, @Param("query") String query, Pageable pageable);
}

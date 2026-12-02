package com.manabandhu.backend.rooms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.web.server.ResponseStatusException;

import com.manabandhu.backend.auth.Actor;
import com.manabandhu.backend.chat.ContactOwnerService;
import com.manabandhu.backend.chat.ConversationParticipantService;
import com.manabandhu.backend.chat.ConversationService;
import com.manabandhu.backend.chat.MessageService;
import com.manabandhu.backend.common.Paging;
import com.manabandhu.backend.common.audit.AdminAuditService;
import com.manabandhu.backend.notifications.Notification;
import com.manabandhu.backend.notifications.NotificationPublisher;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({RoomBookingService.class, RoomInquiryService.class, RoomReportService.class, RoomListingService.class,
        ContactOwnerService.class,
        ConversationParticipantService.class, ConversationService.class, MessageService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RoomRequestConcurrencyTest {

    @Autowired RoomListingRepository listings;
    @Autowired RoomBookingRepository bookings;
    @Autowired RoomInquiryRepository inquiries;
    @Autowired RoomBookingService bookingService;
    @Autowired RoomInquiryService inquiryService;
    @Autowired RoomReportService reportService;
    @Autowired PlatformTransactionManager transactionManager;

    @MockitoBean AdminAuditService audit;
    @MockitoBean NotificationPublisher notifications;

    private final UUID host = UUID.randomUUID();
    private final UUID guest = UUID.randomUUID();
    private UUID listingId;

    @BeforeEach
    void createListing() {
        listingId = listings.save(new RoomListing(host, "Room", null, BigDecimal.valueOf(800),
                "Private Room", "active", "Irving", null, null, null)).getId();
    }

    @Test
    void concurrentBookingsLeaveOnePendingRequest() throws Exception {
        var result = overlap(() -> statusOfCreate(
                () -> bookingService.create(listingId, guest, new CreateRoomBookingInput("Hello"))));
        assertThat(result).isEqualTo(new Results<>(HttpStatus.CREATED, HttpStatus.CONFLICT));
        assertThat(bookings.findByListingIdOrderByCreatedAtDesc(listingId, Paging.firstPage()))
                .singleElement().extracting(RoomBooking::getStatus).isEqualTo("pending");
    }

    @Test
    void concurrentFirstInquiriesReuseOneConversation() throws Exception {
        var actor = new Actor(guest, false, false);
        var input = new RoomInquiryInput(LocalDate.now().plusDays(7), null, null, "Hello");
        var result = overlap(() -> inquiryService.inquire(actor, listingId, input));
        assertThat(result.first().inquiryId()).isNotNull();
        assertThat(result.first().conversationId()).isNotNull();
        assertThat(result.second()).isEqualTo(result.first());
        assertThat(inquiries.findById(result.first().inquiryId()))
                .hasValueSatisfying(inquiry -> assertThat(inquiry.getStayDurationMonths()).isNull());
        verify(notifications).publish(eq(host), eq(guest), eq(Notification.NotificationType.ROOM),
                anyString(), anyString(), eq("/chat/" + result.first().conversationId()));
    }

    @Test
    void concurrentReportsLeaveOneOpenReportForTheReporter() throws Exception {
        var actor = new Actor(guest, false, false);
        var input = new CreateReportInput("spam", null);

        var result = overlap(() -> statusOfCreate(() -> reportService.create(actor, listingId, input)));

        assertThat(result).isEqualTo(new Results<>(HttpStatus.CREATED, HttpStatus.CONFLICT));
        assertThat(reportService.findByReporter(actor))
                .singleElement().extracting(RoomReport::getStatus).isEqualTo("open");
    }

    @Test
    void separateReportersAndPreviouslyResolvedReportsCanSubmit() {
        var actor = new Actor(guest, false, false);
        var other = new Actor(UUID.randomUUID(), false, false);
        var moderator = new Actor(UUID.randomUUID(), true, false);
        var input = new CreateReportInput("spam", null);

        var first = reportService.create(actor, listingId, input);
        assertThat(reportService.create(other, listingId, input).getStatus()).isEqualTo("open");

        reportService.review(moderator, first.getId(), "resolved", "Reviewed");
        assertThat(reportService.create(actor, listingId, input).getStatus()).isEqualTo("open");
        assertThat(reportService.findByReporter(actor)).extracting(RoomReport::getStatus)
                .containsExactlyInAnyOrder("resolved", "open");
    }

    private static HttpStatus statusOfCreate(Runnable create) {
        try {
            create.run();
            return HttpStatus.CREATED;
        } catch (ResponseStatusException error) {
            return HttpStatus.valueOf(error.getStatusCode().value());
        }
    }

    private <T> Results<T> overlap(Supplier<T> request) throws Exception {
        var secondStarted = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var first = transactionManager.getTransaction(new DefaultTransactionDefinition());
            try {
                var firstResult = request.get();
                var second = executor.submit(() -> {
                    secondStarted.countDown();
                    return request.get();
                });
                assertThat(secondStarted.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.get(250, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                transactionManager.commit(first);
                return new Results<>(firstResult, second.get(5, TimeUnit.SECONDS));
            } finally {
                if (!first.isCompleted()) {
                    transactionManager.rollback(first);
                }
            }
        }
    }

    private record Results<T>(T first, T second) {}
}

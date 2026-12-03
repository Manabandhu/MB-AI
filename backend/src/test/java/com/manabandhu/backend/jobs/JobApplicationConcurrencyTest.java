package com.manabandhu.backend.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.manabandhu.backend.notifications.Notification;
import com.manabandhu.backend.notifications.NotificationPublisher;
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

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(JobApplicationService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JobApplicationConcurrencyTest {

    @Autowired JobPostingRepository postings;
    @Autowired JobApplicationRepository applications;
    @Autowired JobApplicationService service;
    @Autowired PlatformTransactionManager transactionManager;

    @MockitoBean NotificationPublisher notifications;

    @Test
    void overlappingApplicationsCreateOneRecordAndOneEmployerNotification() throws Exception {
        var employer = UUID.randomUUID();
        var applicant = UUID.randomUUID();
        var job = postings.save(new JobPosting(employer, null, "SWE", "Acme", "Irving", "Description",
                "FULL_TIME", false, null, null, null, "open"));
        var secondStarted = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var transaction = transactionManager.getTransaction(new DefaultTransactionDefinition());
            try {
                var first = service.create(job.id, applicant, "First application", null);
                var second = executor.submit(() -> {
                    secondStarted.countDown();
                    return service.create(job.id, applicant, "Second application", null);
                });

                assertThat(secondStarted.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.get(250, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                transactionManager.commit(transaction);

                assertThatThrownBy(() -> second.get(5, TimeUnit.SECONDS))
                        .isInstanceOf(ExecutionException.class)
                        .cause().isInstanceOfSatisfying(ResponseStatusException.class,
                                error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
                assertThat(applications.findByJobPostingIdOrderByAppliedAtDesc(job.id))
                        .singleElement().extracting(JobApplication::getId).isEqualTo(first.getId());
            } finally {
                if (!transaction.isCompleted()) {
                    transactionManager.rollback(transaction);
                }
            }
        }
        verify(notifications).publish(eq(employer), eq(applicant), eq(Notification.NotificationType.JOB),
                anyString(), anyString(), eq("/jobs/" + job.id));
    }
}

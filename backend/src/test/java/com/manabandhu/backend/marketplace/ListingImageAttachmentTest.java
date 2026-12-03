package com.manabandhu.backend.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.manabandhu.backend.auth.Actor;
import com.manabandhu.backend.media.MediaService;
import com.manabandhu.backend.media.StorageUrls;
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

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.supabase.project-url=https://storage.example.test"})
@Import({ListingImageService.class, StorageUrls.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ListingImageAttachmentTest {

    @Autowired ListingRepository listings;
    @Autowired ListingCategoryRepository categories;
    @Autowired ListingImageRepository images;
    @Autowired ListingImageService service;
    @Autowired StorageUrls storageUrls;
    @Autowired PlatformTransactionManager transactions;

    @MockitoBean MediaService mediaService;

    private final Actor owner = new Actor(UUID.randomUUID(), false, false);
    private UUID listingId;

    @BeforeEach
    void createListing() {
        var category = categories.save(new ListingCategory("Test", "test-" + UUID.randomUUID()));
        listingId = listings.save(new Listing(owner.id(), category, "Desk", null, BigDecimal.TEN, "USD",
                null, null, false, "active")).getId();
    }

    @Test
    void retryAtPhotoLimitReturnsOriginalWithoutChangingItsOrder() {
        var url = photo(owner.id());
        var original = service.add(owner, listingId, url, 0);
        for (int index = 1; index < MarketplaceRules.MAX_IMAGES; index++) {
            service.add(owner, listingId, photo(owner.id()), index);
        }

        var replay = service.add(owner, listingId, url, 9);
        assertThat(replay.getId()).isEqualTo(original.getId());
        assertThat(replay.getSortOrder()).isZero();
        assertStatus(HttpStatus.CONFLICT, () -> service.add(owner, listingId, photo(owner.id()), 10));
        assertThat(images.countByListingId(listingId)).isEqualTo(MarketplaceRules.MAX_IMAGES);
    }

    @Test
    void existingRowsDoNotBypassListingAndUploadChecks() {
        var stranger = new Actor(UUID.randomUUID(), false, false);
        var valid = photo(owner.id());
        service.add(owner, listingId, valid, 0);
        var invalid = photo(stranger.id());
        images.save(new ListingImage(listingId, invalid, 1));

        assertStatus(HttpStatus.FORBIDDEN, () -> service.add(stranger, listingId, valid, 2));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.add(owner, listingId, invalid, 2));
    }

    @Test
    void overlappingAttachmentsReturnOnePhoto() throws Exception {
        var url = photo(owner.id());
        var secondStarted = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var transaction = transactions.getTransaction(new DefaultTransactionDefinition());
            try {
                var first = service.add(owner, listingId, url, 1);
                var second = executor.submit(() -> {
                    secondStarted.countDown();
                    return service.add(owner, listingId, url, 2);
                });
                assertThat(secondStarted.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.get(250, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                transactions.commit(transaction);

                var replay = second.get(5, TimeUnit.SECONDS);
                assertThat(replay.getId()).isEqualTo(first.getId());
                assertThat(replay.getSortOrder()).isEqualTo(1);
                assertThat(images.countByListingId(listingId)).isEqualTo(1);
            } finally {
                if (!transaction.isCompleted()) transactions.rollback(transaction);
            }
        }
    }

    private String photo(UUID uploader) {
        return storageUrls.publicUrl("marketplace", uploader + "/" + UUID.randomUUID() + ".jpg");
    }

    private static void assertStatus(HttpStatus status, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode()).isEqualTo(status));
    }
}

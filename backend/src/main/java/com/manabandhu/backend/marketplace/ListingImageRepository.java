package com.manabandhu.backend.marketplace;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ListingImageRepository extends JpaRepository<ListingImage, UUID> {
    List<ListingImage> findByListingIdOrderBySortOrderAsc(UUID listingId);

    void deleteByListingId(UUID listingId);

    long countByListingId(UUID listingId);

    Optional<ListingImage> findFirstByListingIdAndUrlOrderByCreatedAtAscIdAsc(UUID listingId, String url);

    List<ListingImage> findByListingIdInOrderBySortOrderAscCreatedAtAsc(java.util.Collection<UUID> listingIds);
}

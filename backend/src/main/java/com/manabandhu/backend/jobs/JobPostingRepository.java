package com.manabandhu.backend.jobs;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

interface JobPostingRepository extends JpaRepository<JobPosting, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select posting from JobPosting posting where posting.id = :id")
    Optional<JobPosting> findByIdForUpdate(@Param("id") UUID id);

    List<JobPosting> findByStatusOrderByCreatedAtDesc(String status);

    List<JobPosting> findByCategoryIdAndStatusOrderByCreatedAtDesc(UUID categoryId, String status);

    List<JobPosting> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    Page<JobPosting> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

    long countByStatus(String status);

    long countByOwnerId(UUID ownerId);
}

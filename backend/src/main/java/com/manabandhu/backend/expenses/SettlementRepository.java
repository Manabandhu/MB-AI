package com.manabandhu.backend.expenses;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SettlementRepository extends JpaRepository<Settlement, UUID> {
    boolean existsByGroupId(UUID groupId);

    List<Settlement> findByGroupIdOrderByCreatedAtDesc(UUID groupId);

    List<Settlement> findByGroupIdIn(List<UUID> groupIds);

    List<Settlement> findByFromUserIdOrToUserIdOrderByCreatedAtDesc(UUID fromUserId, UUID toUserId);

    Optional<Settlement> findById(UUID id);

    @Query("SELECT s.groupId FROM Settlement s WHERE s.id = :id")
    Optional<UUID> findGroupIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Settlement s WHERE s.id = :id")
    Optional<Settlement> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByGroupIdAndFromUserIdAndToUserIdAndStatus(UUID groupId, UUID fromUserId, UUID toUserId, String status);

    @Query("""
            SELECT COUNT(s) > 0 FROM Settlement s
            WHERE s.groupId = :groupId AND LOWER(s.status) = 'pending'
              AND (s.fromUserId = :userId OR s.toUserId = :userId)
            """)
    boolean existsPendingForGroupMember(@Param("groupId") UUID groupId, @Param("userId") UUID userId);

    /** Settlements the user paid or received with the given lowercase status. */
    @Query("SELECT COUNT(s) FROM Settlement s WHERE (s.fromUserId = :userId OR s.toUserId = :userId) AND LOWER(s.status) = :status")
    long countForUserWithStatus(@Param("userId") UUID userId, @Param("status") String status);

    /** Completed settlement totals the user paid or received, one row per currency: {currency, amount}. */
    @Query("SELECT s.currency, SUM(s.amount) FROM Settlement s WHERE (s.fromUserId = :userId OR s.toUserId = :userId) "
            + "AND LOWER(s.status) = 'completed' GROUP BY s.currency ORDER BY s.currency")
    List<Object[]> completedTotalsForUser(@Param("userId") UUID userId);
}

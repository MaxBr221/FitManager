package com.fitmanager.billing;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubscriptionRepository
        extends JpaRepository<Subscription, UUID>, JpaSpecificationExecutor<Subscription> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Subscription s WHERE s.id = :id")
    Optional<Subscription> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT s FROM Subscription s"
                    + " WHERE s.gatewayProvider = :provider"
                    + " AND s.externalSubscriptionId = :externalId")
    Optional<Subscription> findByProviderAndExternalIdForUpdate(
            @Param("provider") String provider, @Param("externalId") String externalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT s FROM Subscription s"
                    + " WHERE s.status = 'PAST_DUE'"
                    + " AND s.pastDueSince IS NOT NULL"
                    + " AND s.pastDueSince <= :cutoff"
                    + " ORDER BY s.id ASC")
    List<Subscription> findOverduePastDueForUpdate(@Param("cutoff") Instant cutoff);

    @Query(
            "SELECT COUNT(s) > 0 FROM Subscription s"
                    + " WHERE s.academyId = :academyId"
                    + " AND s.status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAST_DUE')")
    boolean existsOpenByAcademyId(@Param("academyId") UUID academyId);
}

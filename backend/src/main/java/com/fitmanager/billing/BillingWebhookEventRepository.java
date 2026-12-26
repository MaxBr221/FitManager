package com.fitmanager.billing;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillingWebhookEventRepository extends JpaRepository<BillingWebhookEvent, UUID> {

    @Modifying
    @Query(
            value =
                    "INSERT INTO billing_webhook_events"
                            + " (id, gateway_provider, external_event_id, event_type,"
                            + " subscription_id, processed_at)"
                            + " VALUES (:id, :provider, :eventId, :eventType,"
                            + " :subscriptionId, :processedAt)"
                            + " ON CONFLICT (gateway_provider, external_event_id) DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("provider") String provider,
            @Param("eventId") String eventId,
            @Param("eventType") String eventType,
            @Param("subscriptionId") UUID subscriptionId,
            @Param("processedAt") Instant processedAt);
}

package com.fitmanager.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Registro append-only de idempotência para eventos recebidos de webhooks de cobrança (SAAS-06). */
@Entity
@Immutable
@Table(name = "billing_webhook_events")
public class BillingWebhookEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "gateway_provider", nullable = false, updatable = false, length = 40)
    private String gatewayProvider;

    @Column(name = "external_event_id", nullable = false, updatable = false, length = 120)
    private String externalEventId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 60)
    private BillingWebhookEventType eventType;

    @Column(name = "subscription_id", updatable = false)
    private UUID subscriptionId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected BillingWebhookEvent() {}

    public static BillingWebhookEvent create(
            String gatewayProvider,
            String externalEventId,
            BillingWebhookEventType eventType,
            UUID subscriptionId,
            Instant processedAt) {
        BillingWebhookEvent event = new BillingWebhookEvent();
        event.id = UUID.randomUUID();
        event.gatewayProvider = Objects.requireNonNull(gatewayProvider, "gatewayProvider não pode ser nulo.");
        event.externalEventId = Objects.requireNonNull(externalEventId, "externalEventId não pode ser nulo.");
        event.eventType = Objects.requireNonNull(eventType, "eventType não pode ser nulo.");
        event.subscriptionId = subscriptionId;
        event.processedAt = Objects.requireNonNull(processedAt, "processedAt não pode ser nulo.");
        return event;
    }

    public UUID getId() {
        return id;
    }

    public String getGatewayProvider() {
        return gatewayProvider;
    }

    public String getExternalEventId() {
        return externalEventId;
    }

    public BillingWebhookEventType getEventType() {
        return eventType;
    }

    public UUID getSubscriptionId() {
        return subscriptionId;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}

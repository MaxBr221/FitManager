package com.fitmanager.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Saída segura de uma assinatura SaaS de academia (SAAS-06, SAAS-07 — zero PII). */
public record SubscriptionResponse(
        UUID id,
        UUID academyId,
        UUID planId,
        SubscriptionStatus status,
        String gatewayProvider,
        String externalSubscriptionId,
        String checkoutUrl,
        BigDecimal amountBrl,
        Instant currentPeriodStart,
        Instant currentPeriodEnd,
        Instant pastDueSince,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt,
        Instant updatedAt) {

    public static SubscriptionResponse from(Subscription s) {
        return new SubscriptionResponse(
                s.getId(),
                s.getAcademyId(),
                s.getPlanId(),
                s.getStatus(),
                s.getGatewayProvider(),
                s.getExternalSubscriptionId(),
                s.getCheckoutUrl(),
                s.getAmountBrl(),
                s.getCurrentPeriodStart(),
                s.getCurrentPeriodEnd(),
                s.getPastDueSince(),
                s.getCancelledAt(),
                s.getCancellationReason(),
                s.getCreatedAt(),
                s.getUpdatedAt());
    }
}

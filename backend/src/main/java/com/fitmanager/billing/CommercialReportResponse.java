package com.fitmanager.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Relatório comercial consolidado da plataforma SaaS calculado deterministicamente em {@link
 * BigDecimal} BRL (SAAS-07, zero PII).
 */
public record CommercialReportResponse(
        BigDecimal mrrBrl,
        BigDecimal pastDueAmountBrl,
        long activeSubscriptions,
        long pendingPaymentSubscriptions,
        long pastDueSubscriptions,
        long cancelledSubscriptions,
        long expiredSubscriptions,
        long totalSubscriptions,
        BigDecimal delinquencyRatePercent,
        BigDecimal churnRatePercent,
        List<PlanCommercialBreakdown> byPlan,
        Instant generatedAt) {

    public CommercialReportResponse {
        byPlan = List.copyOf(byPlan);
    }

    public record PlanCommercialBreakdown(
            UUID planId,
            String planCode,
            String planName,
            long activeCount,
            long pastDueCount,
            BigDecimal mrrBrl) {}
}

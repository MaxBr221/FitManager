package com.fitmanager.billing;

import com.fitmanager.academy.Plan;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cálculo puro e 100% determinístico em {@link BigDecimal} (escala 2, {@link RoundingMode#HALF_UP})
 * dos indicadores comerciais de assinaturas SaaS (SAAS-07).
 */
public final class CommercialReportCalculator {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private CommercialReportCalculator() {}

    public static CommercialReportResponse calculate(
            List<Subscription> subscriptions, Map<UUID, Plan> plansById, Instant generatedAt) {
        BigDecimal mrr = ZERO;
        BigDecimal pastDueAmount = ZERO;
        long active = 0;
        long pending = 0;
        long pastDue = 0;
        long cancelled = 0;
        long expired = 0;

        Map<UUID, MutablePlanStats> statsByPlan = new HashMap<>();

        for (Subscription sub : subscriptions) {
            MutablePlanStats stats =
                    statsByPlan.computeIfAbsent(sub.getPlanId(), k -> new MutablePlanStats());
            switch (sub.getStatus()) {
                case ACTIVE -> {
                    active++;
                    mrr = mrr.add(sub.getAmountBrl());
                    stats.activeCount++;
                    stats.mrr = stats.mrr.add(sub.getAmountBrl());
                }
                case PENDING_PAYMENT -> pending++;
                case PAST_DUE -> {
                    pastDue++;
                    pastDueAmount = pastDueAmount.add(sub.getAmountBrl());
                    stats.pastDueCount++;
                }
                case CANCELLED -> cancelled++;
                case EXPIRED -> expired++;
            }
        }

        long total = subscriptions.size();
        BigDecimal delinquencyRate = percent(pastDue, active + pastDue);
        BigDecimal churnRate = percent(cancelled + expired, total);

        List<CommercialReportResponse.PlanCommercialBreakdown> breakdown =
                statsByPlan.entrySet().stream()
                        .map(
                                entry -> {
                                    Plan plan = plansById.get(entry.getKey());
                                    String code = plan != null ? plan.getCode() : "UNKNOWN";
                                    String name = plan != null ? plan.getName() : "Plano removido";
                                    MutablePlanStats s = entry.getValue();
                                    return new CommercialReportResponse.PlanCommercialBreakdown(
                                            entry.getKey(),
                                            code,
                                            name,
                                            s.activeCount,
                                            s.pastDueCount,
                                            scale(s.mrr));
                                })
                        .sorted(
                                Comparator.comparing(
                                                CommercialReportResponse.PlanCommercialBreakdown::mrrBrl)
                                        .reversed()
                                        .thenComparing(
                                                CommercialReportResponse.PlanCommercialBreakdown::planCode))
                        .toList();

        return new CommercialReportResponse(
                scale(mrr),
                scale(pastDueAmount),
                active,
                pending,
                pastDue,
                cancelled,
                expired,
                total,
                delinquencyRate,
                churnRate,
                breakdown,
                generatedAt);
    }

    private static BigDecimal percent(long numerator, long denominator) {
        if (denominator <= 0 || numerator <= 0) {
            return ZERO;
        }
        return BigDecimal.valueOf(numerator)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class MutablePlanStats {
        long activeCount;
        long pastDueCount;
        BigDecimal mrr = ZERO;
    }
}

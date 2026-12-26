package com.fitmanager.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitmanager.academy.Plan;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class CommercialReportCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-25T23:00:00Z");

    @Test
    void returnsZeroedMetricsForEmptyList() {
        CommercialReportResponse report = CommercialReportCalculator.calculate(List.of(), Map.of(), NOW);

        assertThat(report.mrrBrl()).isEqualByComparingTo("0.00");
        assertThat(report.pastDueAmountBrl()).isEqualByComparingTo("0.00");
        assertThat(report.delinquencyRatePercent()).isEqualByComparingTo("0.00");
        assertThat(report.churnRatePercent()).isEqualByComparingTo("0.00");
        assertThat(report.totalSubscriptions()).isZero();
        assertThat(report.byPlan()).isEmpty();
    }

    @Test
    void computesDeterministicMrrDelinquencyChurnAndPlanBreakdown() {
        Plan starter = Plan.create("STARTER", "Starter", null, new BigDecimal("99.90"), 30, 2, 30, NOW);
        Plan pro = Plan.create("PRO", "Profissional", null, new BigDecimal("249.90"), 150, 10, 150, NOW);

        Subscription s1 =
                Subscription.createPending(
                        UUID.randomUUID(), UUID.randomUUID(), pro.getId(), "NOOP", "e1", null, pro.getMonthlyPriceBrl(), NOW);
        s1.activate(NOW, NOW.plusSeconds(86400), NOW);

        Subscription s2 =
                Subscription.createPending(
                        UUID.randomUUID(), UUID.randomUUID(), starter.getId(), "NOOP", "e2", null, starter.getMonthlyPriceBrl(), NOW);
        s2.activate(NOW, NOW.plusSeconds(86400), NOW);
        s2.markPastDue(NOW.plusSeconds(10));

        Subscription s3 =
                Subscription.createPending(
                        UUID.randomUUID(), UUID.randomUUID(), starter.getId(), "NOOP", "e3", null, starter.getMonthlyPriceBrl(), NOW);
        s3.cancel(NOW.plusSeconds(20), "Troca de sistema");

        Subscription s4 =
                Subscription.createPending(
                        UUID.randomUUID(), UUID.randomUUID(), pro.getId(), "NOOP", "e4", null, pro.getMonthlyPriceBrl(), NOW);
        s4.expire(NOW.plusSeconds(30));

        CommercialReportResponse report =
                CommercialReportCalculator.calculate(
                        List.of(s1, s2, s3, s4),
                        Map.of(starter.getId(), starter, pro.getId(), pro),
                        NOW);

        assertThat(report.mrrBrl()).isEqualByComparingTo("249.90");
        assertThat(report.pastDueAmountBrl()).isEqualByComparingTo("99.90");
        assertThat(report.activeSubscriptions()).isEqualTo(1);
        assertThat(report.pastDueSubscriptions()).isEqualTo(1);
        assertThat(report.cancelledSubscriptions()).isEqualTo(1);
        assertThat(report.expiredSubscriptions()).isEqualTo(1);
        assertThat(report.totalSubscriptions()).isEqualTo(4);
        assertThat(report.delinquencyRatePercent()).isEqualByComparingTo("50.00");
        assertThat(report.churnRatePercent()).isEqualByComparingTo("50.00");
        assertThat(report.byPlan()).hasSize(2);
        assertThat(report.byPlan().getFirst().planCode()).isEqualTo("PRO");
        assertThat(report.byPlan().getFirst().mrrBrl()).isEqualByComparingTo("249.90");
    }
}

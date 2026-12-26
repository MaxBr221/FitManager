package com.fitmanager.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssistantTrendsCalculatorTest {

    @Test
    void classifiesImprovingStableDecliningInsufficientAndZeroDenominator() {
        var insufficient =
                AssistantTrendsCalculator.calculateMetricTrend(
                        new BigDecimal("100"), new BigDecimal("200"), false);
        assertThat(insufficient.direction()).isEqualTo(TrendDirection.INSUFFICIENT_DATA);
        assertThat(insufficient.deltaPercent()).isNull();

        var improving =
                AssistantTrendsCalculator.calculateMetricTrend(
                        new BigDecimal("1000"), new BigDecimal("1100"), true);
        assertThat(improving.direction()).isEqualTo(TrendDirection.IMPROVING);
        assertThat(improving.deltaPercent()).isEqualByComparingTo("10.00");

        var stable =
                AssistantTrendsCalculator.calculateMetricTrend(
                        new BigDecimal("1000"), new BigDecimal("1020"), true);
        assertThat(stable.direction()).isEqualTo(TrendDirection.STABLE);
        assertThat(stable.deltaPercent()).isEqualByComparingTo("2.00");

        var declining =
                AssistantTrendsCalculator.calculateMetricTrend(
                        new BigDecimal("1000"), new BigDecimal("900"), true);
        assertThat(declining.direction()).isEqualTo(TrendDirection.DECLINING);
        assertThat(declining.deltaPercent()).isEqualByComparingTo("-10.00");

        var fromZero =
                AssistantTrendsCalculator.calculateMetricTrend(
                        BigDecimal.ZERO, new BigDecimal("500"), true);
        assertThat(fromZero.direction()).isEqualTo(TrendDirection.IMPROVING);
        assertThat(fromZero.deltaPercent()).isNull();
    }

    @Test
    void formatsSummaryTextAndMasksExerciseNameInToString() {
        var ex =
                new StudentTrendsResponse.ExerciseLoadTrend(
                        UUID.randomUUID(),
                        "Supino Reto",
                        TrendDirection.IMPROVING,
                        new BigDecimal("60.00"),
                        new BigDecimal("70.00"),
                        new BigDecimal("10.00"),
                        new BigDecimal("16.67"));
        assertThat(ex.toString()).doesNotContain("Supino Reto");

        String text =
                AssistantTrendsCalculator.buildSummaryText(
                        30,
                        4,
                        3,
                        AssistantTrendsCalculator.calculateMetricTrend(
                                BigDecimal.ONE, new BigDecimal("3"), true),
                        AssistantTrendsCalculator.calculateMetricTrend(
                                new BigDecimal("1000"), new BigDecimal("1200"), true),
                        List.of(ex));
        assertThat(text).contains("1 em alta");
    }
}

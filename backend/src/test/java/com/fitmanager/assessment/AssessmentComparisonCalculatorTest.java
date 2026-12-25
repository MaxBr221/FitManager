package com.fitmanager.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssessmentComparisonCalculatorTest {

    private static final UUID ACADEMY_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID AUTHOR_ID = UUID.randomUUID();
    private static final Instant T1 = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void computesExactBigDecimalDeltasPercentChangeAndMasksToString() {
        Assessment base =
                Assessment.create(
                        ACADEMY_ID,
                        STUDENT_ID,
                        AUTHOR_ID,
                        LocalDate.of(2026, 11, 1),
                        new BigDecimal("80.00"),
                        new BigDecimal("176.00"),
                        new BigDecimal("20.00"),
                        BodyMeasurements.builder().waistCm(new BigDecimal("90.00")).build(),
                        "Nota privada base",
                        T1);
        Assessment target =
                Assessment.create(
                        ACADEMY_ID,
                        STUDENT_ID,
                        AUTHOR_ID,
                        LocalDate.of(2026, 12, 1),
                        new BigDecimal("74.00"),
                        new BigDecimal("176.00"),
                        new BigDecimal("16.50"),
                        BodyMeasurements.builder().waistCm(new BigDecimal("84.50")).build(),
                        "Nota privada alvo",
                        T2);

        AssessmentComparisonResponse response =
                AssessmentComparisonCalculator.compare(List.of(base, target), base, target);

        assertThat(response.baseAssessmentId()).isEqualTo(base.getId());
        assertThat(response.targetAssessmentId()).isEqualTo(target.getId());
        assertThat(response.totalAssessments()).isEqualTo(2);

        assertThat(response.weightKg().from()).isEqualByComparingTo("80.00");
        assertThat(response.weightKg().to()).isEqualByComparingTo("74.00");
        assertThat(response.weightKg().delta()).isEqualByComparingTo("-6.00");
        assertThat(response.weightKg().delta().scale()).isEqualTo(2);
        assertThat(response.weightKg().percentChange()).isEqualByComparingTo("-7.50");
        assertThat(response.weightKg().percentChange().scale()).isEqualTo(2);

        MetricDeltaResponse halfUp =
                AssessmentComparisonCalculator.computeDelta(
                        new BigDecimal("3.00"), new BigDecimal("5.00"));
        assertThat(halfUp.delta()).isEqualByComparingTo("2.00");
        assertThat(halfUp.percentChange()).isEqualByComparingTo("66.67");
        assertThat(halfUp.percentChange().scale()).isEqualTo(2);

        assertThat(response.heightCm().delta()).isEqualByComparingTo("0.00");
        assertThat(response.heightCm().percentChange()).isEqualByComparingTo("0.00");

        assertThat(response.bodyFatPercent().delta()).isEqualByComparingTo("-3.50");
        assertThat(response.bodyFatPercent().percentChange()).isEqualByComparingTo("-17.50");

        assertThat(response.measurements().waistCm().delta()).isEqualByComparingTo("-5.50");
        assertThat(response.measurements().waistCm().percentChange()).isEqualByComparingTo("-6.11");
        assertThat(response.measurements().neckCm()).isNull();

        assertThat(response.series())
                .extracting(StudentAssessmentResponse::id)
                .containsExactly(base.getId(), target.getId());

        assertThat(response.toString())
                .doesNotContain("80.00")
                .doesNotContain("74.00")
                .doesNotContain("Nota privada");
        assertThat(response.weightKg().toString()).doesNotContain("-6.00");
        assertThat(response.measurements().toString()).doesNotContain("-5.50");
    }

    @Test
    void handlesZeroBaseMissingSidesAndEmptySeriesSafely() {
        MetricDeltaResponse zeroBase =
                AssessmentComparisonCalculator.computeDelta(
                        BigDecimal.ZERO.setScale(2), new BigDecimal("5.00"));
        assertThat(zeroBase.delta()).isEqualByComparingTo("5.00");
        assertThat(zeroBase.percentChange()).isNull();

        MetricDeltaResponse oneSideNull =
                AssessmentComparisonCalculator.computeDelta(new BigDecimal("80.00"), null);
        assertThat(oneSideNull.from()).isEqualByComparingTo("80.00");
        assertThat(oneSideNull.to()).isNull();
        assertThat(oneSideNull.delta()).isNull();
        assertThat(oneSideNull.percentChange()).isNull();

        assertThat(AssessmentComparisonCalculator.computeDelta(null, null)).isNull();

        AssessmentComparisonResponse empty =
                AssessmentComparisonCalculator.compare(List.of(), null, null);
        assertThat(empty.baseAssessmentId()).isNull();
        assertThat(empty.targetAssessmentId()).isNull();
        assertThat(empty.totalAssessments()).isZero();
        assertThat(empty.series()).isEmpty();
    }
}

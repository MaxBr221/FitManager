package com.fitmanager.assessment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Calculador puro e determinístico em {@code BigDecimal} (escala 2) para comparação entre duas
 * avaliações físicas e montagem da série temporal de gráficos (AVA-05).
 */
final class AssessmentComparisonCalculator {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private AssessmentComparisonCalculator() {}

    static AssessmentComparisonResponse compare(
            List<Assessment> chronologicalSeries, Assessment base, Assessment target) {
        Objects.requireNonNull(chronologicalSeries, "chronologicalSeries não pode ser nulo.");

        List<StudentAssessmentResponse> series =
                chronologicalSeries.stream().map(StudentAssessmentResponse::from).toList();

        BodyMeasurements baseM = base != null ? base.getMeasurements() : BodyMeasurements.empty();
        BodyMeasurements targetM =
                target != null ? target.getMeasurements() : BodyMeasurements.empty();

        BodyMeasurementsDeltaResponse measurementsDelta =
                new BodyMeasurementsDeltaResponse(
                        computeDelta(baseM.getNeckCm(), targetM.getNeckCm()),
                        computeDelta(baseM.getChestCm(), targetM.getChestCm()),
                        computeDelta(baseM.getWaistCm(), targetM.getWaistCm()),
                        computeDelta(baseM.getAbdomenCm(), targetM.getAbdomenCm()),
                        computeDelta(baseM.getHipCm(), targetM.getHipCm()),
                        computeDelta(baseM.getRightArmCm(), targetM.getRightArmCm()),
                        computeDelta(baseM.getLeftArmCm(), targetM.getLeftArmCm()),
                        computeDelta(baseM.getRightThighCm(), targetM.getRightThighCm()),
                        computeDelta(baseM.getLeftThighCm(), targetM.getLeftThighCm()),
                        computeDelta(baseM.getRightCalfCm(), targetM.getRightCalfCm()),
                        computeDelta(baseM.getLeftCalfCm(), targetM.getLeftCalfCm()));

        return new AssessmentComparisonResponse(
                base != null ? base.getId() : null,
                base != null ? base.getAssessedOn() : null,
                target != null ? target.getId() : null,
                target != null ? target.getAssessedOn() : null,
                series.size(),
                computeDelta(
                        base != null ? base.getWeightKg() : null,
                        target != null ? target.getWeightKg() : null),
                computeDelta(
                        base != null ? base.getHeightCm() : null,
                        target != null ? target.getHeightCm() : null),
                computeDelta(
                        base != null ? base.getBodyFatPercent() : null,
                        target != null ? target.getBodyFatPercent() : null),
                measurementsDelta,
                series);
    }

    static MetricDeltaResponse computeDelta(BigDecimal from, BigDecimal to) {
        if (from == null && to == null) {
            return null;
        }
        if (from == null || to == null) {
            return new MetricDeltaResponse(from, to, null, null);
        }
        BigDecimal delta = to.subtract(from).setScale(2, RoundingMode.HALF_UP);
        BigDecimal percentChange =
                from.compareTo(BigDecimal.ZERO) == 0
                        ? null
                        : delta.multiply(ONE_HUNDRED).divide(from, 2, RoundingMode.HALF_UP);
        return new MetricDeltaResponse(from, to, delta, percentChange);
    }
}

package com.fitmanager.assessment;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Comparativo determinístico entre duas avaliações físicas e série cronológica pronta para
 * gráficos, omitindo {@code observations}, {@code authorUserId}, {@code studentId} e {@code
 * academyId} ({@code AVA-05}, {@code SEG-06}).
 */
public record AssessmentComparisonResponse(
        UUID baseAssessmentId,
        LocalDate baseAssessedOn,
        UUID targetAssessmentId,
        LocalDate targetAssessedOn,
        int totalAssessments,
        MetricDeltaResponse weightKg,
        MetricDeltaResponse heightCm,
        MetricDeltaResponse bodyFatPercent,
        BodyMeasurementsDeltaResponse measurements,
        List<StudentAssessmentResponse> series) {

    public AssessmentComparisonResponse {
        Objects.requireNonNull(series, "series não pode ser nulo.");
        series = List.copyOf(series);
    }

    @Override
    public String toString() {
        return "AssessmentComparisonResponse[baseAssessmentId="
                + baseAssessmentId
                + ", targetAssessmentId="
                + targetAssessmentId
                + ", totalAssessments="
                + totalAssessments
                + "]";
    }
}

package com.fitmanager.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão de resposta de uma Avaliação Física sem expor {@code academyId} nem dados sensíveis em
 * logs ({@code ADR-0001}, {@code SEG-06}).
 */
public record AssessmentResponse(
        UUID id,
        UUID studentId,
        UUID authorUserId,
        LocalDate assessedOn,
        BigDecimal weightKg,
        BigDecimal heightCm,
        BigDecimal bodyFatPercent,
        BodyMeasurementsResponse measurements,
        String observations,
        Instant createdAt,
        Instant updatedAt) {

    public static AssessmentResponse from(Assessment assessment) {
        Objects.requireNonNull(assessment, "assessment não pode ser nulo.");
        return new AssessmentResponse(
                assessment.getId(),
                assessment.getStudentId(),
                assessment.getAuthorUserId(),
                assessment.getAssessedOn(),
                assessment.getWeightKg(),
                assessment.getHeightCm(),
                assessment.getBodyFatPercent(),
                BodyMeasurementsResponse.from(assessment.getMeasurements()),
                assessment.getObservations(),
                assessment.getCreatedAt(),
                assessment.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "AssessmentResponse[id="
                + id
                + ", studentId="
                + studentId
                + ", assessedOn="
                + assessedOn
                + "]";
    }
}

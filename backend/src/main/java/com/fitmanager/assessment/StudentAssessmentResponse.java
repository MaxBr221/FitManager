package com.fitmanager.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão restrita de Avaliação Física para autoatendimento do próprio aluno (AVA-04, ALU-09),
 * omitindo {@code observations}, {@code authorUserId}, {@code studentId} e {@code academyId}, e
 * mascarando dados sensíveis em {@code toString()} ({@code SEG-06}).
 */
public record StudentAssessmentResponse(
        UUID id,
        LocalDate assessedOn,
        BigDecimal weightKg,
        BigDecimal heightCm,
        BigDecimal bodyFatPercent,
        BodyMeasurementsResponse measurements,
        Instant createdAt,
        Instant updatedAt) {

    public static StudentAssessmentResponse from(Assessment assessment) {
        Objects.requireNonNull(assessment, "assessment não pode ser nulo.");
        return new StudentAssessmentResponse(
                assessment.getId(),
                assessment.getAssessedOn(),
                assessment.getWeightKg(),
                assessment.getHeightCm(),
                assessment.getBodyFatPercent(),
                BodyMeasurementsResponse.from(assessment.getMeasurements()),
                assessment.getCreatedAt(),
                assessment.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "StudentAssessmentResponse[id=" + id + ", assessedOn=" + assessedOn + "]";
    }
}

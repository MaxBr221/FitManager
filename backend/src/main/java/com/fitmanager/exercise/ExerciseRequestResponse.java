package com.fitmanager.exercise;

import java.time.Instant;
import java.util.UUID;

/** Saída segura de uma solicitação de exercício (sem {@code academyId}, {@code SEG-06}). */
public record ExerciseRequestResponse(
        UUID id,
        UUID studentId,
        UUID currentExerciseId,
        ExerciseRequestType requestType,
        String requestedExerciseName,
        String reason,
        ExerciseRequestStatus status,
        String reviewNote,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static ExerciseRequestResponse from(ExerciseRequest r) {
        return new ExerciseRequestResponse(
                r.getId(),
                r.getStudentId(),
                r.getCurrentExerciseId(),
                r.getRequestType(),
                r.getRequestedExerciseName(),
                r.getReason(),
                r.getStatus(),
                r.getReviewNote(),
                r.getReviewedAt(),
                r.getCreatedAt(),
                r.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "ExerciseRequestResponse[id="
                + id
                + ", requestType="
                + requestType
                + ", status="
                + status
                + "]";
    }
}

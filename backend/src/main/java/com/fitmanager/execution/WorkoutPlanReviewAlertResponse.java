package com.fitmanager.execution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Alerta puramente informativo de ficha liberada que pode precisar de revisão (EVO-08). */
public record WorkoutPlanReviewAlertResponse(
        UUID workoutPlanId,
        String title,
        UUID studentId,
        String studentName,
        String studentEmail,
        LocalDate startsOn,
        LocalDate endsOn,
        Instant releasedAt,
        Integer daysSinceRelease,
        long completedSessionsCount,
        Instant lastSessionStartedAt,
        Integer daysSinceLastSession,
        WorkoutPlanReviewReason primaryReason,
        List<WorkoutPlanReviewReason> reasons) {

    public WorkoutPlanReviewAlertResponse {
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(title, "title não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(studentName, "studentName não pode ser nulo.");
        Objects.requireNonNull(studentEmail, "studentEmail não pode ser nulo.");
        Objects.requireNonNull(primaryReason, "primaryReason não pode ser nulo.");
        reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons não pode ser nulo."));
    }

    @Override
    public String toString() {
        return "WorkoutPlanReviewAlertResponse[workoutPlanId="
                + workoutPlanId
                + ", studentId="
                + studentId
                + ", primaryReason="
                + primaryReason
                + ", completedSessionsCount="
                + completedSessionsCount
                + "]";
    }
}

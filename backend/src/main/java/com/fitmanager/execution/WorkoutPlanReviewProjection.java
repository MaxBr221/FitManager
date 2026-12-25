package com.fitmanager.execution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Projeção agregada de ficha liberada com uso real concluído para avaliação de revisão (EVO-08). */
public record WorkoutPlanReviewProjection(
        UUID workoutPlanId,
        String title,
        UUID studentId,
        String studentName,
        String studentEmail,
        LocalDate startsOn,
        LocalDate endsOn,
        Instant releasedAt,
        long completedSessionsCount,
        Instant lastSessionStartedAt) {

    @Override
    public String toString() {
        return "WorkoutPlanReviewProjection[workoutPlanId="
                + workoutPlanId
                + ", studentId="
                + studentId
                + ", completedSessionsCount="
                + completedSessionsCount
                + "]";
    }
}

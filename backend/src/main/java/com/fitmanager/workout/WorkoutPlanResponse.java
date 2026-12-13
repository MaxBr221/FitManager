package com.fitmanager.workout;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Visão de resposta de uma Ficha de Treino sem expor identificadores internos de tenancy. */
public record WorkoutPlanResponse(
        UUID id,
        UUID studentId,
        UUID createdByUserId,
        UUID sourcePlanId,
        String title,
        String goal,
        String notes,
        WorkoutPlanStatus status,
        LocalDate startsOn,
        LocalDate endsOn,
        Instant releasedAt,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static WorkoutPlanResponse from(WorkoutPlan workoutPlan) {
        Objects.requireNonNull(workoutPlan, "workoutPlan não pode ser nulo.");
        return new WorkoutPlanResponse(
                workoutPlan.getId(),
                workoutPlan.getStudentId(),
                workoutPlan.getCreatedByUserId(),
                workoutPlan.getSourcePlanId(),
                workoutPlan.getTitle(),
                workoutPlan.getGoal(),
                workoutPlan.getNotes(),
                workoutPlan.getStatus(),
                workoutPlan.getStartsOn(),
                workoutPlan.getEndsOn(),
                workoutPlan.getReleasedAt(),
                workoutPlan.getArchivedAt(),
                workoutPlan.getCreatedAt(),
                workoutPlan.getUpdatedAt());
    }
}

package com.fitmanager.workout;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Visão de resposta de uma Divisão de Treino sem expor {@code academyId}. */
public record WorkoutDayResponse(
        UUID id,
        UUID workoutPlanId,
        String divisionCode,
        String title,
        int position,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    public static WorkoutDayResponse from(WorkoutDay workoutDay) {
        Objects.requireNonNull(workoutDay, "workoutDay não pode ser nulo.");
        return new WorkoutDayResponse(
                workoutDay.getId(),
                workoutDay.getWorkoutPlanId(),
                workoutDay.getDivisionCode(),
                workoutDay.getTitle(),
                workoutDay.getPosition(),
                workoutDay.getNotes(),
                workoutDay.getCreatedAt(),
                workoutDay.getUpdatedAt());
    }
}

package com.fitmanager.exercise;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Visão pública de um exercício visível no catálogo da academia (padrão ou personalizado). */
public record ExerciseResponse(
        UUID id,
        String name,
        MuscleGroup muscleGroup,
        Equipment equipment,
        String description,
        String videoUrl,
        ExerciseOrigin origin,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Instant deactivatedAt) {

    public static ExerciseResponse from(Exercise exercise) {
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        return new ExerciseResponse(
                exercise.getId(),
                exercise.getName(),
                exercise.getMuscleGroup(),
                exercise.getEquipment(),
                exercise.getDescription(),
                exercise.getVideoUrl(),
                exercise.isGlobal() ? ExerciseOrigin.GLOBAL : ExerciseOrigin.CUSTOM,
                exercise.isActive(),
                exercise.getCreatedAt(),
                exercise.getUpdatedAt(),
                exercise.getDeactivatedAt());
    }
}

package com.fitmanager.exercise;

import java.time.Instant;
import java.util.UUID;

/** Representação de saída de um Exercício Padrão da biblioteca global compartilhada. */
public record StandardExerciseResponse(
        UUID id,
        String name,
        MuscleGroup muscleGroup,
        Equipment equipment,
        String description,
        String videoUrl,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Instant deactivatedAt) {

    public static StandardExerciseResponse from(Exercise exercise) {
        return new StandardExerciseResponse(
                exercise.getId(),
                exercise.getName(),
                exercise.getMuscleGroup(),
                exercise.getEquipment(),
                exercise.getDescription(),
                exercise.getVideoUrl(),
                exercise.isActive(),
                exercise.getCreatedAt(),
                exercise.getUpdatedAt(),
                exercise.getDeactivatedAt());
    }
}

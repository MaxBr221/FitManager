package com.fitmanager.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Visão de resposta de um Exercício Executado sem expor identificadores internos de tenancy. */
public record ExecutedExerciseResponse(
        UUID id,
        UUID exerciseId,
        UUID prescribedExerciseId,
        int position,
        Integer prescribedSets,
        String prescribedReps,
        BigDecimal prescribedLoadKg,
        Integer prescribedRestSeconds,
        ExecutedExerciseStatus status,
        String notes,
        Instant createdAt,
        Instant updatedAt,
        List<ExecutedSetResponse> sets) {

    public ExecutedExerciseResponse {
        sets = List.copyOf(Objects.requireNonNull(sets, "sets não pode ser nulo."));
    }

    public static ExecutedExerciseResponse from(
            ExecutedExercise exercise, List<ExecutedSet> sets) {
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        Objects.requireNonNull(sets, "sets não pode ser nulo.");
        return new ExecutedExerciseResponse(
                exercise.getId(),
                exercise.getExerciseId(),
                exercise.getPrescribedExerciseId(),
                exercise.getPosition(),
                exercise.getPrescribedSets(),
                exercise.getPrescribedReps(),
                exercise.getPrescribedLoadKg(),
                exercise.getPrescribedRestSeconds(),
                exercise.getStatus(),
                exercise.getNotes(),
                exercise.getCreatedAt(),
                exercise.getUpdatedAt(),
                sets.stream().map(ExecutedSetResponse::from).toList());
    }
}

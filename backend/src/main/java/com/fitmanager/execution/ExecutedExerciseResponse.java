package com.fitmanager.execution;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão de resposta de um Exercício Executado separando explicitamente origem, prescrição imutável
 * ({@code prescribed}) e execução real ({@code performed}) sem expor identificadores internos de
 * tenancy (EVO-04).
 */
public record ExecutedExerciseResponse(
        UUID id,
        UUID exerciseId,
        int position,
        ExecutedExerciseOrigin origin,
        PrescribedSnapshotResponse prescribed,
        PerformedSummaryResponse performed,
        Instant createdAt,
        Instant updatedAt,
        List<ExecutedSetResponse> sets) {

    public ExecutedExerciseResponse {
        Objects.requireNonNull(origin, "origin não pode ser nulo.");
        Objects.requireNonNull(performed, "performed não pode ser nulo.");
        sets = List.copyOf(Objects.requireNonNull(sets, "sets não pode ser nulo."));
        if (origin == ExecutedExerciseOrigin.PRESCRIBED && prescribed == null) {
            throw new IllegalArgumentException(
                    "prescribed não pode ser nulo quando origin é PRESCRIBED.");
        }
        if (origin == ExecutedExerciseOrigin.EXTRA && prescribed != null) {
            throw new IllegalArgumentException(
                    "prescribed deve ser nulo quando origin é EXTRA.");
        }
    }

    public static ExecutedExerciseResponse from(
            ExecutedExercise exercise, List<ExecutedSet> sets) {
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        Objects.requireNonNull(sets, "sets não pode ser nulo.");
        return new ExecutedExerciseResponse(
                exercise.getId(),
                exercise.getExerciseId(),
                exercise.getPosition(),
                exercise.getOrigin(),
                PrescribedSnapshotResponse.fromOrNull(exercise),
                PerformedSummaryResponse.from(exercise, sets),
                exercise.getCreatedAt(),
                exercise.getUpdatedAt(),
                sets.stream().map(ExecutedSetResponse::from).toList());
    }
}

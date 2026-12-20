package com.fitmanager.execution;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Snapshot imutável da prescrição original copiado para a sessão (EVO-04). */
public record PrescribedSnapshotResponse(
        UUID prescribedExerciseId,
        int sets,
        String reps,
        BigDecimal loadKg,
        Integer restSeconds) {

    public PrescribedSnapshotResponse {
        Objects.requireNonNull(reps, "reps não pode ser nulo em exercício prescrito.");
    }

    public static PrescribedSnapshotResponse fromOrNull(ExecutedExercise exercise) {
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        if (!exercise.isFromPrescription()) {
            return null;
        }
        return new PrescribedSnapshotResponse(
                exercise.getPrescribedExerciseId(),
                Objects.requireNonNull(
                        exercise.getPrescribedSets(),
                        "prescribedSets não pode ser nulo em exercício prescrito."),
                Objects.requireNonNull(
                        exercise.getPrescribedReps(),
                        "prescribedReps não pode ser nulo em exercício prescrito."),
                exercise.getPrescribedLoadKg(),
                exercise.getPrescribedRestSeconds());
    }
}

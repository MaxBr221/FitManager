package com.fitmanager.execution;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Resumo determinístico da execução real de um Exercício Executado, calculado em Java apenas sobre
 * séries concluídas ({@code completed == true}) (EVO-04).
 */
public record PerformedSummaryResponse(
        ExecutedExerciseStatus status,
        String notes,
        int totalSets,
        int completedSets,
        int totalCompletedReps,
        BigDecimal maxCompletedLoadKg,
        BigDecimal totalVolumeKg) {

    public PerformedSummaryResponse {
        Objects.requireNonNull(status, "status não pode ser nulo.");
    }

    public static PerformedSummaryResponse from(ExecutedExercise exercise, List<ExecutedSet> sets) {
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        Objects.requireNonNull(sets, "sets não pode ser nulo.");

        int completedSets = 0;
        int totalCompletedReps = 0;
        BigDecimal maxCompletedLoadKg = null;
        BigDecimal totalVolumeKg = null;

        for (ExecutedSet set : sets) {
            Objects.requireNonNull(set, "set não pode ser nulo.");
            if (!set.isCompleted()) {
                continue;
            }
            completedSets++;
            Integer reps = set.getPerformedReps();
            BigDecimal loadKg = set.getPerformedLoadKg();
            if (reps != null) {
                totalCompletedReps = Math.addExact(totalCompletedReps, reps);
            }
            if (loadKg != null
                    && (maxCompletedLoadKg == null || loadKg.compareTo(maxCompletedLoadKg) > 0)) {
                maxCompletedLoadKg = loadKg;
            }
            if (reps != null && loadKg != null) {
                BigDecimal setVolume = loadKg.multiply(BigDecimal.valueOf(reps));
                totalVolumeKg =
                        totalVolumeKg == null ? setVolume : totalVolumeKg.add(setVolume);
            }
        }

        return new PerformedSummaryResponse(
                exercise.getStatus(),
                exercise.getNotes(),
                sets.size(),
                completedSets,
                totalCompletedReps,
                maxCompletedLoadKg == null
                        ? null
                        : maxCompletedLoadKg.setScale(2, RoundingMode.UNNECESSARY),
                totalVolumeKg == null
                        ? null
                        : totalVolumeKg.setScale(2, RoundingMode.UNNECESSARY));
    }
}

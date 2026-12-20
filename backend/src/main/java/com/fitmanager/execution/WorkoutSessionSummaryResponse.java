package com.fitmanager.execution;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Resumo consolidado de planejado vs realizado em uma Sessão de Treino, calculado de forma
 * determinística em Java a partir dos exercícios executados (EVO-04).
 */
public record WorkoutSessionSummaryResponse(
        int prescribedExercisesCount,
        int completedPrescribedExercisesCount,
        int skippedPrescribedExercisesCount,
        int extraExercisesCount,
        int completedSetsCount,
        BigDecimal totalVolumeKg) {

    public static WorkoutSessionSummaryResponse from(List<ExecutedExerciseResponse> exercises) {
        Objects.requireNonNull(exercises, "exercises não pode ser nulo.");

        int prescribedExercisesCount = 0;
        int completedPrescribedExercisesCount = 0;
        int skippedPrescribedExercisesCount = 0;
        int extraExercisesCount = 0;
        int completedSetsCount = 0;
        BigDecimal totalVolumeKg = null;

        for (ExecutedExerciseResponse exercise : exercises) {
            Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
            if (exercise.origin() == ExecutedExerciseOrigin.PRESCRIBED) {
                prescribedExercisesCount++;
                if (exercise.performed().status() == ExecutedExerciseStatus.COMPLETED) {
                    completedPrescribedExercisesCount++;
                } else if (exercise.performed().status() == ExecutedExerciseStatus.SKIPPED) {
                    skippedPrescribedExercisesCount++;
                }
            } else {
                extraExercisesCount++;
            }
            completedSetsCount += exercise.performed().completedSets();
            BigDecimal exerciseVolume = exercise.performed().totalVolumeKg();
            if (exerciseVolume != null) {
                totalVolumeKg =
                        totalVolumeKg == null ? exerciseVolume : totalVolumeKg.add(exerciseVolume);
            }
        }

        return new WorkoutSessionSummaryResponse(
                prescribedExercisesCount,
                completedPrescribedExercisesCount,
                skippedPrescribedExercisesCount,
                extraExercisesCount,
                completedSetsCount,
                totalVolumeKg == null
                        ? null
                        : totalVolumeKg.setScale(2, RoundingMode.UNNECESSARY));
    }
}

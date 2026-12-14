package com.fitmanager.workout;

import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseOrigin;
import com.fitmanager.exercise.MuscleGroup;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão de resposta de um Exercício Prescrito incluindo resumo do Exercício vinculado sem expor
 * {@code academyId}.
 */
public record PrescribedExerciseResponse(
        UUID id,
        UUID workoutDayId,
        UUID exerciseId,
        ExerciseSummary exercise,
        int position,
        int sets,
        String reps,
        BigDecimal suggestedLoadKg,
        Integer restSeconds,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    public static PrescribedExerciseResponse from(
            PrescribedExercise prescribedExercise, Exercise exercise) {
        Objects.requireNonNull(prescribedExercise, "prescribedExercise não pode ser nulo.");
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        return new PrescribedExerciseResponse(
                prescribedExercise.getId(),
                prescribedExercise.getWorkoutDayId(),
                prescribedExercise.getExerciseId(),
                ExerciseSummary.from(exercise),
                prescribedExercise.getPosition(),
                prescribedExercise.getSets(),
                prescribedExercise.getReps(),
                prescribedExercise.getSuggestedLoadKg(),
                prescribedExercise.getRestSeconds(),
                prescribedExercise.getNotes(),
                prescribedExercise.getCreatedAt(),
                prescribedExercise.getUpdatedAt());
    }

    /** Resumo do Exercício catalogado vinculado à prescrição (preserva itens inativos). */
    public record ExerciseSummary(
            UUID id,
            String name,
            MuscleGroup muscleGroup,
            Equipment equipment,
            String videoUrl,
            ExerciseOrigin origin,
            boolean active) {

        public static ExerciseSummary from(Exercise exercise) {
            Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
            return new ExerciseSummary(
                    exercise.getId(),
                    exercise.getName(),
                    exercise.getMuscleGroup(),
                    exercise.getEquipment(),
                    exercise.getVideoUrl(),
                    exercise.isGlobal() ? ExerciseOrigin.GLOBAL : ExerciseOrigin.CUSTOM,
                    exercise.isActive());
        }
    }
}

package com.fitmanager.workout;

import java.util.Objects;
import java.util.UUID;

/**
 * Visão somente-leitura de uma Divisão de Treino disponível na ficha atual do aluno, com contagem
 * de exercícios prescritos e sem expor {@code academyId} (ALP-02).
 */
public record StudentWorkoutDayResponse(
        UUID id,
        UUID workoutPlanId,
        String divisionCode,
        String title,
        int position,
        String notes,
        int exercisesCount) {

    public static StudentWorkoutDayResponse from(WorkoutDay workoutDay, int exercisesCount) {
        Objects.requireNonNull(workoutDay, "workoutDay não pode ser nulo.");
        return new StudentWorkoutDayResponse(
                workoutDay.getId(),
                workoutDay.getWorkoutPlanId(),
                workoutDay.getDivisionCode(),
                workoutDay.getTitle(),
                workoutDay.getPosition(),
                workoutDay.getNotes(),
                exercisesCount);
    }
}

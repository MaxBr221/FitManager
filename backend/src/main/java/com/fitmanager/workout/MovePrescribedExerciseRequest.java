package com.fitmanager.workout;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Payload HTTP para mover um Exercício Prescrito para outra Divisão de Treino da mesma Ficha.
 */
public record MovePrescribedExerciseRequest(
        @NotNull(message = "Divisão de treino de destino é obrigatória.") UUID targetWorkoutDayId,
        @Min(value = 1, message = "Posição do exercício prescrito deve ser no mínimo 1.")
                Integer position) {

    public MovePrescribedExerciseCommand toCommand() {
        return new MovePrescribedExerciseCommand(targetWorkoutDayId, position);
    }
}

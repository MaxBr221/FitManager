package com.fitmanager.workout;

import java.math.BigDecimal;
import java.util.UUID;

/** Comando de aplicação para vinculação e edição de Exercício Prescrito em Divisão de Treino. */
public record SavePrescribedExerciseCommand(
        UUID exerciseId,
        Integer position,
        int sets,
        String reps,
        BigDecimal suggestedLoadKg,
        Integer restSeconds,
        String notes) {

    public SavePrescribedExerciseCommand(
            UUID exerciseId,
            int sets,
            String reps,
            BigDecimal suggestedLoadKg,
            Integer restSeconds,
            String notes) {
        this(exerciseId, null, sets, reps, suggestedLoadKg, restSeconds, notes);
    }
}

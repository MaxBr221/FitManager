package com.fitmanager.workout;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Payload HTTP para adicionar ou editar Exercício Prescrito em uma Divisão de Treino por
 * Profissional.
 */
public record SavePrescribedExerciseRequest(
        @NotNull(message = "Exercício é obrigatório.") UUID exerciseId,
        @Min(value = 1, message = "Posição do exercício prescrito deve ser no mínimo 1.")
                Integer position,
        @NotNull(message = "Quantidade de séries é obrigatória.")
                @Min(value = 1, message = "Quantidade de séries deve ser no mínimo 1.")
                @Max(
                        value = PrescribedExercise.MAX_SETS,
                        message = "Quantidade de séries deve ser no máximo 50.")
                Integer sets,
        @NotBlank(message = "Repetições prescritas são obrigatórias.")
                @Size(
                        max = PrescribedExercise.MAX_REPS_LENGTH,
                        message = "Repetições prescritas devem ter no máximo 40 caracteres.")
                String reps,
        @DecimalMin(value = "0.00", message = "Carga sugerida não pode ser negativa.")
                @DecimalMax(
                        value = "9999.99",
                        message = "Carga sugerida deve ser no máximo 9999,99 kg.")
                @Digits(
                        integer = 4,
                        fraction = 2,
                        message =
                                "Carga sugerida deve ter no máximo 4 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal suggestedLoadKg,
        @Min(value = 0, message = "Tempo de descanso não pode ser negativo.")
                @Max(
                        value = PrescribedExercise.MAX_REST_SECONDS,
                        message = "Tempo de descanso deve ser no máximo 600 segundos.")
                Integer restSeconds,
        @Size(
                        max = PrescribedExercise.MAX_NOTES_LENGTH,
                        message =
                                "Observações do exercício prescrito devem ter no máximo 500"
                                        + " caracteres.")
                String notes) {

    @JsonCreator
    public SavePrescribedExerciseRequest {
        reps = DomainText.normalizeOptionalPreservingControlChars(reps);
        notes = DomainText.stripOptional(notes);
    }

    public SavePrescribedExerciseRequest(
            UUID exerciseId,
            Integer sets,
            String reps,
            BigDecimal suggestedLoadKg,
            Integer restSeconds,
            String notes) {
        this(exerciseId, null, sets, reps, suggestedLoadKg, restSeconds, notes);
    }

    public SavePrescribedExerciseCommand toCommand() {
        return new SavePrescribedExerciseCommand(
                exerciseId, position, sets, reps, suggestedLoadKg, restSeconds, notes);
    }
}

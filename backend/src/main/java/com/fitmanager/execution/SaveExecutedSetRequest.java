package com.fitmanager.execution;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Payload HTTP para registrar ou atualizar uma Série Executada. */
public record SaveExecutedSetRequest(
        @Min(value = 0, message = "Repetições realizadas devem ser maiores ou iguais a 0.")
                Integer performedReps,
        @DecimalMin(value = "0.00", message = "Carga realizada não pode ser negativa.")
                @DecimalMax(
                        value = "9999.99",
                        message = "Carga realizada deve ser no máximo 9999,99 kg.")
                @Digits(
                        integer = 4,
                        fraction = 2,
                        message =
                                "Carga realizada deve ter no máximo 4 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal performedLoadKg,
        boolean completed,
        @Size(
                        max = ExecutedSet.MAX_NOTES_LENGTH,
                        message =
                                "Observações da série devem ter no máximo "
                                        + ExecutedSet.MAX_NOTES_LENGTH
                                        + " caracteres.")
                String notes) {

    public SaveExecutedSetRequest {
        notes = DomainText.normalizeOptionalPreservingControlChars(notes);
    }

    public SaveExecutedSetCommand toCommand() {
        return new SaveExecutedSetCommand(performedReps, performedLoadKg, completed, notes);
    }
}

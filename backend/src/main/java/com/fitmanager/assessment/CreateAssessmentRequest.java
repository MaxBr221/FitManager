package com.fitmanager.assessment;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Payload HTTP de criação de Avaliação Física com peso, altura e % de gordura opcionais. */
public record CreateAssessmentRequest(
        LocalDate assessedOn,
        @DecimalMin(value = "0.0", inclusive = false, message = "Peso deve ser maior que 0 kg.")
                @DecimalMax(value = "500.00", message = "Peso deve ser de até 500,00 kg.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message = "Peso deve ter no máximo 3 dígitos inteiros e 2 casas decimais.")
                BigDecimal weightKg,
        @DecimalMin(value = "0.0", inclusive = false, message = "Altura deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Altura deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Altura deve ter no máximo 3 dígitos inteiros e 2 casas decimais.")
                BigDecimal heightCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = true,
                        message = "Percentual de gordura deve ser maior ou igual a 0%.")
                @DecimalMax(
                        value = "75.00",
                        message = "Percentual de gordura deve ser de até 75,00%.")
                @Digits(
                        integer = 2,
                        fraction = 2,
                        message =
                                "Percentual de gordura deve ter no máximo 2 dígitos inteiros e 2"
                                        + " casas decimais.")
                BigDecimal bodyFatPercent) {

    public CreateAssessmentCommand toCommand() {
        return new CreateAssessmentCommand(assessedOn, weightKg, heightCm, bodyFatPercent);
    }

    @Override
    public String toString() {
        return "CreateAssessmentRequest[hasAssessedOn="
                + (assessedOn != null)
                + ", hasWeight="
                + (weightKg != null)
                + ", hasHeight="
                + (heightCm != null)
                + ", hasBodyFat="
                + (bodyFatPercent != null)
                + "]";
    }
}

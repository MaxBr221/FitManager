package com.fitmanager.assessment;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Comando interno de criação de Avaliação Física com biometria, medidas e observações opcionais. */
public record CreateAssessmentCommand(
        LocalDate assessedOn,
        BigDecimal weightKg,
        BigDecimal heightCm,
        BigDecimal bodyFatPercent,
        BodyMeasurements measurements,
        String observations) {

    public CreateAssessmentCommand(
            LocalDate assessedOn,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPercent) {
        this(assessedOn, weightKg, heightCm, bodyFatPercent, null, null);
    }

    @Override
    public String toString() {
        return "CreateAssessmentCommand[hasAssessedOn="
                + (assessedOn != null)
                + ", hasWeight="
                + (weightKg != null)
                + ", hasHeight="
                + (heightCm != null)
                + ", hasBodyFat="
                + (bodyFatPercent != null)
                + ", hasMeasurements="
                + (measurements != null && !measurements.isEmpty())
                + ", hasObservations="
                + (observations != null && !observations.isBlank())
                + "]";
    }
}

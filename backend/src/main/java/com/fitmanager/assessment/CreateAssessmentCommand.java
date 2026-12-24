package com.fitmanager.assessment;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Comando interno de criação de Avaliação Física com biometria opcional (AVA-02). */
public record CreateAssessmentCommand(
        LocalDate assessedOn,
        BigDecimal weightKg,
        BigDecimal heightCm,
        BigDecimal bodyFatPercent) {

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
                + "]";
    }
}

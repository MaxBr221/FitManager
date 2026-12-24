package com.fitmanager.assessment;

import java.math.BigDecimal;

/** Comando interno de atualização dos dados biométricos de uma Avaliação Física (AVA-02). */
public record UpdateAssessmentBiometricsCommand(
        BigDecimal weightKg, BigDecimal heightCm, BigDecimal bodyFatPercent) {

    @Override
    public String toString() {
        return "UpdateAssessmentBiometricsCommand[hasWeight="
                + (weightKg != null)
                + ", hasHeight="
                + (heightCm != null)
                + ", hasBodyFat="
                + (bodyFatPercent != null)
                + "]";
    }
}

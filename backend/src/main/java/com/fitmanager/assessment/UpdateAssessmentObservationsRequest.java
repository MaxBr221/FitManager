package com.fitmanager.assessment;

import jakarta.validation.constraints.Size;

/**
 * Payload HTTP de atualização ou limpeza de observações opcionais de uma Avaliação Física (AVA-03).
 *
 * <p>{@code toString()} omite o texto livre para evitar vazamento de dados de saúde em logs ({@code
 * SEG-06}).
 */
public record UpdateAssessmentObservationsRequest(
        @Size(
                        max = Assessment.MAX_OBSERVATIONS_LENGTH,
                        message =
                                "Observações devem ter no máximo "
                                        + Assessment.MAX_OBSERVATIONS_LENGTH
                                        + " caracteres.")
                String observations) {

    @Override
    public String toString() {
        return "UpdateAssessmentObservationsRequest[hasObservations="
                + (observations != null && !observations.isBlank())
                + "]";
    }
}

package com.fitmanager.exercise;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Payload de análise (aprovação ou recusa) de solicitação pelo profissional (EXE-09). */
public record ReviewExerciseRequestBody(
        @NotNull(message = "Decisão é obrigatória.") ExerciseRequestStatus decision,
        @Size(
                        max = ExerciseRequest.MAX_REVIEW_NOTE_LENGTH,
                        message = "Observação da análise deve ter no máximo 500 caracteres.")
                String note) {

    @Override
    public String toString() {
        return "ReviewExerciseRequestBody[decision=" + decision + "]";
    }
}

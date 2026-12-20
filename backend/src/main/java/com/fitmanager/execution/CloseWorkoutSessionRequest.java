package com.fitmanager.execution;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Size;

/**
 * Payload HTTP opcional para concluir ou cancelar uma Sessão de Treino. {@code notes == null}
 * preserva as observações existentes; string em branco limpa explicitamente as observações.
 */
public record CloseWorkoutSessionRequest(
        @Size(
                        max = WorkoutSession.MAX_NOTES_LENGTH,
                        message =
                                "Observações da sessão devem ter no máximo "
                                        + WorkoutSession.MAX_NOTES_LENGTH
                                        + " caracteres.")
                String notes) {

    public CloseWorkoutSessionRequest {
        notes = DomainText.trimLateralSpacesPreservingEmpty(notes);
    }

    public CloseWorkoutSessionCommand toCommand() {
        return new CloseWorkoutSessionCommand(notes);
    }
}

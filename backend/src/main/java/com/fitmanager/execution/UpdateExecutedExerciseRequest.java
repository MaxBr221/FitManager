package com.fitmanager.execution;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Size;

/**
 * Payload HTTP para atualizar status e/ou observações de um Exercício Executado. {@code notes ==
 * null} preserva o texto existente; string em branco limpa explicitamente.
 */
public record UpdateExecutedExerciseRequest(
        ExecutedExerciseStatus status,
        @Size(
                        max = ExecutedExercise.MAX_NOTES_LENGTH,
                        message =
                                "Observações do exercício executado devem ter no máximo "
                                        + ExecutedExercise.MAX_NOTES_LENGTH
                                        + " caracteres.")
                String notes) {

    public UpdateExecutedExerciseRequest {
        notes = DomainText.trimLateralSpacesPreservingEmpty(notes);
    }

    public UpdateExecutedExerciseCommand toCommand() {
        return new UpdateExecutedExerciseCommand(status, notes);
    }
}

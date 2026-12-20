package com.fitmanager.execution;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Payload HTTP para adicionar um exercício avulso em uma sessão em andamento. */
public record AddExecutedExerciseRequest(
        @NotNull(message = "Exercício é obrigatório.") UUID exerciseId,
        @Size(
                        max = ExecutedExercise.MAX_NOTES_LENGTH,
                        message =
                                "Observações do exercício executado devem ter no máximo "
                                        + ExecutedExercise.MAX_NOTES_LENGTH
                                        + " caracteres.")
                String notes) {

    public AddExecutedExerciseRequest {
        notes = DomainText.normalizeOptionalPreservingControlChars(notes);
    }

    public AddExecutedExerciseCommand toCommand() {
        return new AddExecutedExerciseCommand(exerciseId, notes);
    }
}

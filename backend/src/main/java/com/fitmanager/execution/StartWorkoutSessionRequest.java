package com.fitmanager.execution;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Payload HTTP para o aluno iniciar uma Sessão de Treino. */
public record StartWorkoutSessionRequest(
        UUID workoutDayId,
        @Size(
                        max = WorkoutSession.MAX_NOTES_LENGTH,
                        message =
                                "Observações da sessão devem ter no máximo "
                                        + WorkoutSession.MAX_NOTES_LENGTH
                                        + " caracteres.")
                String notes) {

    public StartWorkoutSessionRequest {
        notes = DomainText.normalizeOptionalPreservingControlChars(notes);
    }

    public StartWorkoutSessionCommand toCommand() {
        return new StartWorkoutSessionCommand(workoutDayId, notes);
    }
}

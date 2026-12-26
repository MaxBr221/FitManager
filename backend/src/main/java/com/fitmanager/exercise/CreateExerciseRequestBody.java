package com.fitmanager.exercise;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Payload de criação de solicitação de exercício pelo aluno (EXE-09). */
public record CreateExerciseRequestBody(
        @NotNull(message = "Tipo de solicitação é obrigatório.") ExerciseRequestType requestType,
        UUID currentExerciseId,
        @NotBlank(message = "Nome do exercício solicitado é obrigatório.")
                @Size(
                        max = ExerciseRequest.MAX_NAME_LENGTH,
                        message = "Nome do exercício solicitado deve ter no máximo 120 caracteres.")
                String requestedExerciseName,
        @NotBlank(message = "Motivo da solicitação é obrigatório.")
                @Size(
                        max = ExerciseRequest.MAX_REASON_LENGTH,
                        message = "Motivo da solicitação deve ter no máximo 500 caracteres.")
                String reason) {

    @Override
    public String toString() {
        return "CreateExerciseRequestBody[redacted]";
    }
}

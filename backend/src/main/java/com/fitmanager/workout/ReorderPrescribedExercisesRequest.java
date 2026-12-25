package com.fitmanager.workout;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Payload HTTP para reordenar integralmente os Exercícios Prescritos de uma Divisão de Treino. */
public record ReorderPrescribedExercisesRequest(
        @NotEmpty(message = "Lista de exercícios prescritos para reordenação é obrigatória.")
                @Size(
                        max = 200,
                        message = "Lista de exercícios prescritos deve ter no máximo 200 itens.")
                List<@NotNull(message = "Identificador de exercício prescrito não pode ser nulo.") UUID>
                        prescribedExerciseIds) {

    public ReorderPrescribedExercisesRequest {
        prescribedExerciseIds =
                prescribedExerciseIds == null
                        ? null
                        : Collections.unmodifiableList(new ArrayList<>(prescribedExerciseIds));
    }

    public ReorderPrescribedExercisesCommand toCommand() {
        return new ReorderPrescribedExercisesCommand(prescribedExerciseIds);
    }
}

package com.fitmanager.workout;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Payload HTTP para reordenar integralmente as Divisões de Treino de uma Ficha. */
public record ReorderWorkoutDaysRequest(
        @NotEmpty(message = "Lista de divisões para reordenação é obrigatória.")
                List<@NotNull(message = "Identificador de divisão não pode ser nulo.") UUID>
                        dayIds) {

    public ReorderWorkoutDaysRequest {
        dayIds = dayIds == null ? null : Collections.unmodifiableList(new ArrayList<>(dayIds));
    }

    public ReorderWorkoutDaysCommand toCommand() {
        return new ReorderWorkoutDaysCommand(dayIds);
    }
}

package com.fitmanager.workout;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Comando de aplicação para duplicação de uma Ficha de Treino existente para o mesmo aluno ou outro
 * aluno elegível da mesma Academia (TRE-10).
 */
public record DuplicateWorkoutPlanCommand(
        UUID targetStudentId,
        String title,
        String goal,
        String notes,
        LocalDate startsOn,
        LocalDate endsOn) {

    private static final DuplicateWorkoutPlanCommand EMPTY =
            new DuplicateWorkoutPlanCommand(null, null, null, null, null, null);

    public static DuplicateWorkoutPlanCommand empty() {
        return EMPTY;
    }
}

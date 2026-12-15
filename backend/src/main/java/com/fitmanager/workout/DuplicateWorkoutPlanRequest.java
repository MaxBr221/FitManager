package com.fitmanager.workout;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Payload HTTP opcional para duplicação de uma Ficha de Treino existente no escopo autenticado da
 * academia (TRE-10).
 */
public record DuplicateWorkoutPlanRequest(
        UUID targetStudentId,
        @Pattern(
                        regexp = "(?s).*\\S.*",
                        message =
                                "Título da ficha de treino, quando informado, não pode ser em"
                                        + " branco.")
                @Size(
                        max = WorkoutPlan.MAX_TITLE_LENGTH,
                        message = "Título da ficha de treino deve ter no máximo 120 caracteres.")
                String title,
        @Size(
                        max = WorkoutPlan.MAX_GOAL_LENGTH,
                        message = "Objetivo da ficha de treino deve ter no máximo 200 caracteres.")
                String goal,
        @Size(
                        max = WorkoutPlan.MAX_NOTES_LENGTH,
                        message =
                                "Observações da ficha de treino devem ter no máximo 2000"
                                        + " caracteres.")
                String notes,
        LocalDate startsOn,
        LocalDate endsOn) {

    public DuplicateWorkoutPlanRequest {
        title = DomainText.trimLateralSpacesPreservingEmpty(title);
        goal = DomainText.normalizeOptionalPreservingControlChars(goal);
        notes = DomainText.stripOptional(notes);
    }

    public DuplicateWorkoutPlanCommand toCommand() {
        return new DuplicateWorkoutPlanCommand(
                targetStudentId, title, goal, notes, startsOn, endsOn);
    }
}

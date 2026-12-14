package com.fitmanager.workout;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Payload HTTP para criação e atualização de metadados de Ficha de Treino por Profissional da
 * academia.
 */
public record SaveWorkoutPlanRequest(
        @NotBlank(message = "Título da ficha de treino é obrigatório.")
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
                                "Observações da ficha de treino devem ter no máximo 2000 caracteres.")
                String notes,
        LocalDate startsOn,
        LocalDate endsOn) {

    public SaveWorkoutPlanRequest {
        title = DomainText.normalizeOptionalPreservingControlChars(title);
        goal = DomainText.normalizeOptionalPreservingControlChars(goal);
        notes = DomainText.stripOptional(notes);
    }

    public SaveWorkoutPlanCommand toCommand() {
        return new SaveWorkoutPlanCommand(title, goal, notes, startsOn, endsOn);
    }
}

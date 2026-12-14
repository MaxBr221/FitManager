package com.fitmanager.workout;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload HTTP para criação e edição de Divisão de Treino dentro de uma Ficha de Treino por
 * Profissional.
 */
public record SaveWorkoutDayRequest(
        @Size(
                        max = WorkoutDay.MAX_DIVISION_CODE_LENGTH,
                        message = "Código da divisão deve ter no máximo 16 caracteres.")
                String divisionCode,
        @NotBlank(message = "Título da divisão de treino é obrigatório.")
                @Size(
                        max = WorkoutDay.MAX_TITLE_LENGTH,
                        message = "Título da divisão de treino deve ter no máximo 120 caracteres.")
                String title,
        @Size(
                        max = WorkoutDay.MAX_NOTES_LENGTH,
                        message =
                                "Observações da divisão de treino devem ter no máximo 500"
                                        + " caracteres.")
                String notes) {

    public SaveWorkoutDayRequest {
        divisionCode = DomainText.normalizeOptionalPreservingControlChars(divisionCode);
        title = DomainText.normalizeOptionalPreservingControlChars(title);
        notes = DomainText.stripOptional(notes);
    }

    public SaveWorkoutDayCommand toCommand() {
        return new SaveWorkoutDayCommand(divisionCode, title, notes);
    }
}

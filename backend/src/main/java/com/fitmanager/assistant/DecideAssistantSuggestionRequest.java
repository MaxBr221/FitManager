package com.fitmanager.assistant;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Decisão humana explícita de aprovação ou recusa de uma Sugestão Assistida (IA-05). */
public record DecideAssistantSuggestionRequest(
        @NotNull(message = "Decisão é obrigatória (APPROVED ou REJECTED).")
                AssistantSuggestionStatus decision,
        @NotNull(message = "Confirmação explícita é obrigatória.") Boolean explicitConfirmation,
        @Size(
                        max = AssistantSuggestion.MAX_DECISION_NOTE_LENGTH,
                        message = "Observação da decisão deve ter no máximo 500 caracteres.")
                String note) {

    @Override
    public String toString() {
        return "DecideAssistantSuggestionRequest[decision="
                + decision
                + ", explicitConfirmation="
                + explicitConfirmation
                + ", hasNote="
                + (note != null && !note.isBlank())
                + "]";
    }
}

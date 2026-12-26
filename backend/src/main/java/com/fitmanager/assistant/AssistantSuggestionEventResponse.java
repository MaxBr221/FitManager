package com.fitmanager.assistant;

import java.time.Instant;
import java.util.UUID;

/** Representação imutável de um evento de geração ou decisão de Sugestão Assistida (IA-06). */
public record AssistantSuggestionEventResponse(
        UUID id,
        UUID suggestionId,
        UUID studentId,
        UUID actorUserId,
        AssistantSuggestionEventType eventType,
        String note,
        Instant occurredAt) {

    public static AssistantSuggestionEventResponse from(AssistantSuggestionEvent event) {
        return new AssistantSuggestionEventResponse(
                event.getId(),
                event.getSuggestionId(),
                event.getStudentId(),
                event.getActorUserId(),
                event.getEventType(),
                event.getNote(),
                event.getOccurredAt());
    }

    @Override
    public String toString() {
        return "AssistantSuggestionEventResponse[id="
                + id
                + ", suggestionId="
                + suggestionId
                + ", eventType="
                + eventType
                + "]";
    }
}

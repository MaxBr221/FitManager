package com.fitmanager.assistant;

import java.time.Instant;
import java.util.UUID;

/** Representação persistida de uma Sugestão Assistida e sua decisão humana (IA-05, IA-06). */
public record AssistantSuggestionRecordResponse(
        UUID id,
        UUID studentId,
        UUID referenceExerciseId,
        SuggestionCategory category,
        SuggestionSeverity severity,
        String title,
        String rationale,
        int windowDays,
        AssistantSuggestionStatus status,
        boolean requiresHumanApproval,
        boolean autoApplied,
        UUID generatedByUserId,
        UUID decidedByUserId,
        String decisionNote,
        Instant decidedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static AssistantSuggestionRecordResponse from(AssistantSuggestion entity) {
        return new AssistantSuggestionRecordResponse(
                entity.getId(),
                entity.getStudentId(),
                entity.getReferenceExerciseId(),
                entity.getCategory(),
                entity.getSeverity(),
                entity.getTitle(),
                entity.getRationale(),
                entity.getWindowDays(),
                entity.getStatus(),
                entity.isRequiresHumanApproval(),
                entity.isAutoApplied(),
                entity.getGeneratedByUserId(),
                entity.getDecidedByUserId(),
                entity.getDecisionNote(),
                entity.getDecidedAt(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "AssistantSuggestionRecordResponse[id="
                + id
                + ", category="
                + category
                + ", status="
                + status
                + ", autoApplied="
                + autoApplied
                + "]";
    }
}

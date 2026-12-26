package com.fitmanager.assistant;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lista determinística de pontos sugeridos para avaliação humana do profissional (IA-04). */
public record StudentReviewSuggestionsResponse(
        UUID studentId,
        int windowDays,
        List<ReviewSuggestionItem> suggestions,
        String disclaimer,
        Instant generatedAt) {

    public record ReviewSuggestionItem(
            SuggestionCategory category,
            SuggestionSeverity severity,
            String title,
            String rationale,
            UUID referenceExerciseId,
            boolean requiresHumanApproval,
            AssistantSuggestionStatus status) {

        @Override
        public String toString() {
            return "ReviewSuggestionItem[category="
                    + category
                    + ", severity="
                    + severity
                    + ", status="
                    + status
                    + "]";
        }
    }

    @Override
    public String toString() {
        return "StudentReviewSuggestionsResponse[studentId="
                + studentId
                + ", windowDays="
                + windowDays
                + ", count="
                + suggestions.size()
                + "]";
    }
}

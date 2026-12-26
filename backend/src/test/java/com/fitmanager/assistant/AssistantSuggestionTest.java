package com.fitmanager.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssistantSuggestionTest {

    private static final Instant NOW = Instant.parse("2026-12-26T14:00:00Z");

    @Test
    void requiresExplicitHumanConfirmationAndSingleFinalDecision() {
        AssistantSuggestion suggestion =
                AssistantSuggestion.createPending(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        SuggestionCategory.LOW_FREQUENCY,
                        SuggestionSeverity.ATTENTION,
                        "Queda de frequência",
                        "As sessões concluídas caíram na última quinzena.",
                        30,
                        UUID.randomUUID(),
                        NOW);

        assertThat(suggestion.getStatus()).isEqualTo(AssistantSuggestionStatus.PENDING_REVIEW);
        assertThat(suggestion.isRequiresHumanApproval()).isTrue();
        assertThat(suggestion.isAutoApplied()).isFalse();
        assertThat(suggestion.toString())
                .doesNotContain("Queda de frequência")
                .doesNotContain("quinzena");

        UUID reviewerId = UUID.randomUUID();
        assertThatThrownBy(
                        () ->
                                suggestion.decide(
                                        AssistantSuggestionStatus.APPROVED,
                                        false,
                                        reviewerId,
                                        "Tentativa sem confirmação",
                                        NOW.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                suggestion.decide(
                                        AssistantSuggestionStatus.PENDING_REVIEW,
                                        true,
                                        reviewerId,
                                        null,
                                        NOW.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);

        suggestion.decide(
                AssistantSuggestionStatus.APPROVED,
                true,
                reviewerId,
                "  Vou conversar com o aluno.  ",
                NOW.plusSeconds(30));

        assertThat(suggestion.getStatus()).isEqualTo(AssistantSuggestionStatus.APPROVED);
        assertThat(suggestion.getDecisionNote()).isEqualTo("Vou conversar com o aluno.");
        assertThat(suggestion.getDecidedByUserId()).isEqualTo(reviewerId);

        assertThatThrownBy(
                        () ->
                                suggestion.decide(
                                        AssistantSuggestionStatus.REJECTED,
                                        true,
                                        reviewerId,
                                        "Reverter",
                                        NOW.plusSeconds(60)))
                .isInstanceOf(BusinessRuleException.class);
    }
}

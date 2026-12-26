package com.fitmanager.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssistantSuggestionsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    @Test
    void derivesExpectedSuggestionsWithHumanApprovalRequired() {
        UUID studentId = UUID.randomUUID();
        UUID exId = UUID.randomUUID();

        var summary =
                new StudentHistorySummaryResponse(
                        studentId,
                        30,
                        NOW.minusSeconds(86400L * 30),
                        NOW,
                        3,
                        0,
                        0,
                        9,
                        new BigDecimal("1200.00"),
                        0,
                        2,
                        null,
                        false,
                        null,
                        "Resumo",
                        AssistantAccessPolicy.ANALYTICAL_DISCLAIMER,
                        "LOCAL_DETERMINISTIC",
                        NOW);

        var trends =
                new StudentTrendsResponse(
                        studentId,
                        30,
                        NOW.minusSeconds(86400L * 30),
                        NOW,
                        3,
                        3,
                        new StudentTrendsResponse.MetricTrend(
                                TrendDirection.DECLINING,
                                new BigDecimal("2.00"),
                                new BigDecimal("1.00"),
                                new BigDecimal("-1.00"),
                                new BigDecimal("-50.00")),
                        new StudentTrendsResponse.MetricTrend(
                                TrendDirection.DECLINING,
                                new BigDecimal("800.00"),
                                new BigDecimal("400.00"),
                                new BigDecimal("-400.00"),
                                new BigDecimal("-50.00")),
                        List.of(
                                new StudentTrendsResponse.ExerciseLoadTrend(
                                        exId,
                                        "Supino Reto",
                                        TrendDirection.IMPROVING,
                                        new BigDecimal("60.00"),
                                        new BigDecimal("65.00"),
                                        new BigDecimal("5.00"),
                                        new BigDecimal("8.33"))),
                        "Tendências",
                        AssistantAccessPolicy.ANALYTICAL_DISCLAIMER,
                        NOW);

        var suggestions = AssistantSuggestionsService.deriveSuggestions(summary, trends);
        assertThat(suggestions)
                .extracting(StudentReviewSuggestionsResponse.ReviewSuggestionItem::category)
                .containsExactlyInAnyOrder(
                        SuggestionCategory.LOW_FREQUENCY,
                        SuggestionCategory.VOLUME_DROP,
                        SuggestionCategory.LOAD_PROGRESSION_OPPORTUNITY,
                        SuggestionCategory.PENDING_EXERCISE_REQUESTS,
                        SuggestionCategory.NO_RECENT_ASSESSMENT);
        assertThat(suggestions)
                .allSatisfy(
                        item -> {
                            assertThat(item.requiresHumanApproval()).isTrue();
                            assertThat(item.status())
                                    .isEqualTo(AssistantSuggestionStatus.PENDING_REVIEW);
                            assertThat(item.toString()).doesNotContain("Supino Reto");
                        });
    }
}

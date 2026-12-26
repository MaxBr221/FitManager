package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ExerciseRequestTest {

    private static final Instant NOW = Instant.parse("2026-12-25T23:30:00Z");

    @Test
    void createsPendingRequestAndReviewsOnce() {
        ExerciseRequest req =
                ExerciseRequest.create(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        ExerciseRequestType.ADD_EXERCISE,
                        "  Leg Press 45  ",
                        "  Quero reforçar quadríceps  ",
                        NOW);

        assertThat(req.getStatus()).isEqualTo(ExerciseRequestStatus.PENDING);
        assertThat(req.getRequestedExerciseName()).isEqualTo("Leg Press 45");
        assertThat(req.getReason()).isEqualTo("Quero reforçar quadríceps");
        assertThat(req.toString()).doesNotContain("Leg Press").doesNotContain("quadríceps");

        UUID reviewerId = UUID.randomUUID();
        req.review(ExerciseRequestStatus.APPROVED, reviewerId, "  Ótima sugestão  ", NOW.plusSeconds(60));
        assertThat(req.getStatus()).isEqualTo(ExerciseRequestStatus.APPROVED);
        assertThat(req.getReviewNote()).isEqualTo("Ótima sugestão");
        assertThat(req.getReviewedByUserId()).isEqualTo(reviewerId);

        assertThatThrownBy(
                        () ->
                                req.review(
                                        ExerciseRequestStatus.REJECTED,
                                        reviewerId,
                                        "Mudar ideia",
                                        NOW.plusSeconds(120)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsPendingAsReviewDecisionOrBlankFields() {
        assertThatThrownBy(
                        () ->
                                ExerciseRequest.create(
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        null,
                                        ExerciseRequestType.REPLACE_EXERCISE,
                                        "   ",
                                        "Motivo",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        ExerciseRequest req =
                ExerciseRequest.create(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        ExerciseRequestType.ADD_EXERCISE,
                        "Remada Curvada",
                        "Variação para costas",
                        NOW);
        assertThatThrownBy(
                        () -> req.review(ExerciseRequestStatus.PENDING, UUID.randomUUID(), null, NOW))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsControlCharactersInExerciseName() {
        assertThatThrownBy(
                        () ->
                                ExerciseRequest.create(
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        null,
                                        ExerciseRequestType.ADD_EXERCISE,
                                        "Supino\nInclinado",
                                        "Quero testar variação",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}

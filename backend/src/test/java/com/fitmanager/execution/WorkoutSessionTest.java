package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutSessionTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID WORKOUT_PLAN_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID WORKOUT_DAY_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final Instant STARTED_AT = Instant.parse("2026-12-16T18:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-16T18:15:00Z");
    private static final Instant ENDED_AT = Instant.parse("2026-12-16T19:00:00Z");

    @Test
    void startsLinkedAndUnlinkedSessionsNormalizingNotesAndCompletingAtSameOrLaterInstant() {
        WorkoutSession linked =
                WorkoutSession.start(
                        ACADEMY_ID,
                        STUDENT_ID,
                        WORKOUT_PLAN_ID,
                        WORKOUT_DAY_ID,
                        "  Treino pesado.\nFoco em execução controlada.  ",
                        STARTED_AT);

        assertThat(linked.getId()).isNotNull();
        assertThat(linked.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(linked.getStudentId()).isEqualTo(STUDENT_ID);
        assertThat(linked.getWorkoutPlanId()).isEqualTo(WORKOUT_PLAN_ID);
        assertThat(linked.getWorkoutDayId()).isEqualTo(WORKOUT_DAY_ID);
        assertThat(linked.getStatus()).isEqualTo(WorkoutSessionStatus.IN_PROGRESS);
        assertThat(linked.isInProgress()).isTrue();
        assertThat(linked.isCompleted()).isFalse();
        assertThat(linked.isCancelled()).isFalse();
        assertThat(linked.isTerminal()).isFalse();
        assertThat(linked.getStartedAt()).isEqualTo(STARTED_AT);
        assertThat(linked.getCompletedAt()).isNull();
        assertThat(linked.getCancelledAt()).isNull();
        assertThat(linked.getNotes()).isEqualTo("Treino pesado.\nFoco em execução controlada.");
        assertThat(linked.getCreatedAt()).isEqualTo(STARTED_AT);
        assertThat(linked.getUpdatedAt()).isEqualTo(STARTED_AT);

        linked.updateNotes("  Carga ajustada no supino.  ", UPDATED_AT);
        assertThat(linked.getNotes()).isEqualTo("Carga ajustada no supino.");
        assertThat(linked.getUpdatedAt()).isEqualTo(UPDATED_AT);

        linked.complete(ENDED_AT);
        assertThat(linked.getStatus()).isEqualTo(WorkoutSessionStatus.COMPLETED);
        assertThat(linked.isInProgress()).isFalse();
        assertThat(linked.isCompleted()).isTrue();
        assertThat(linked.isTerminal()).isTrue();
        assertThat(linked.getCompletedAt()).isEqualTo(ENDED_AT);
        assertThat(linked.getCancelledAt()).isNull();
        assertThat(linked.getUpdatedAt()).isEqualTo(ENDED_AT);

        WorkoutSession unlinkedInstantComplete =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, "   ", STARTED_AT);
        assertThat(unlinkedInstantComplete.getWorkoutPlanId()).isNull();
        assertThat(unlinkedInstantComplete.getWorkoutDayId()).isNull();
        assertThat(unlinkedInstantComplete.getNotes()).isNull();

        unlinkedInstantComplete.complete(STARTED_AT);
        assertThat(unlinkedInstantComplete.isCompleted()).isTrue();
        assertThat(unlinkedInstantComplete.getCompletedAt()).isEqualTo(STARTED_AT);
    }

    @Test
    void enforcesMvpPostTerminalImmutabilityForCompletedAndCancelledSessions() {
        WorkoutSession completed =
                WorkoutSession.start(
                        ACADEMY_ID,
                        STUDENT_ID,
                        WORKOUT_PLAN_ID,
                        WORKOUT_DAY_ID,
                        "Nota inicial",
                        STARTED_AT);
        completed.complete(ENDED_AT);

        assertThatThrownBy(() -> completed.updateNotes("Nova nota", ENDED_AT.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> completed.complete(ENDED_AT.plusSeconds(20)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> completed.cancel(ENDED_AT.plusSeconds(30)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(completed::ensureMutable).isInstanceOf(BusinessRuleException.class);
        assertThat(completed.getNotes()).isEqualTo("Nota inicial");
        assertThat(completed.getUpdatedAt()).isEqualTo(ENDED_AT);
        assertThat(completed.getCancelledAt()).isNull();

        WorkoutSession cancelled =
                WorkoutSession.start(
                        ACADEMY_ID,
                        STUDENT_ID,
                        WORKOUT_PLAN_ID,
                        WORKOUT_DAY_ID,
                        "Dor no ombro",
                        STARTED_AT);
        cancelled.cancel(ENDED_AT);

        assertThat(cancelled.getStatus()).isEqualTo(WorkoutSessionStatus.CANCELLED);
        assertThat(cancelled.isCancelled()).isTrue();
        assertThat(cancelled.isTerminal()).isTrue();
        assertThat(cancelled.getCancelledAt()).isEqualTo(ENDED_AT);
        assertThat(cancelled.getCompletedAt()).isNull();
        assertThat(cancelled.getUpdatedAt()).isEqualTo(ENDED_AT);

        assertThatThrownBy(() -> cancelled.updateNotes("Tentativa", ENDED_AT.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> cancelled.complete(ENDED_AT.plusSeconds(20)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> cancelled.cancel(ENDED_AT.plusSeconds(30)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(cancelled::ensureMutable).isInstanceOf(BusinessRuleException.class);
        assertThat(cancelled.getNotes()).isEqualTo("Dor no ombro");
    }

    @Test
    void rejectsInvalidPlanDayPairingNotesEndBeforeStartAndNullGuards() {
        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        WORKOUT_PLAN_ID,
                                        null,
                                        null,
                                        STARTED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        null,
                                        WORKOUT_DAY_ID,
                                        null,
                                        STARTED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        null,
                                        null,
                                        "a".repeat(WorkoutSession.MAX_NOTES_LENGTH + 1),
                                        STARTED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        null,
                                        null,
                                        "Texto\u0007inválido",
                                        STARTED_AT))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        null,
                                        STUDENT_ID,
                                        WORKOUT_PLAN_ID,
                                        WORKOUT_DAY_ID,
                                        null,
                                        STARTED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        ACADEMY_ID,
                                        null,
                                        WORKOUT_PLAN_ID,
                                        WORKOUT_DAY_ID,
                                        null,
                                        STARTED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutSession.start(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        WORKOUT_PLAN_ID,
                                        WORKOUT_DAY_ID,
                                        null,
                                        null))
                .isInstanceOf(NullPointerException.class);

        WorkoutSession session =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, WORKOUT_PLAN_ID, WORKOUT_DAY_ID, null, STARTED_AT);

        assertThatThrownBy(() -> session.complete(STARTED_AT.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> session.cancel(STARTED_AT.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                session.updateNotes(
                                        "a".repeat(WorkoutSession.MAX_NOTES_LENGTH + 1),
                                        UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> session.updateNotes("Nota", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> session.complete(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> session.cancel(null))
                .isInstanceOf(NullPointerException.class);

        assertThat(session.isInProgress()).isTrue();
        assertThat(session.getUpdatedAt()).isEqualTo(STARTED_AT);
    }
}

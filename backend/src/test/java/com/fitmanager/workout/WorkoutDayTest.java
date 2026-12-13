package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutDayTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PLAN_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant CREATED_AT = Instant.parse("2026-12-13T12:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-13T13:00:00Z");

    @Test
    void createsUpdatesAndReordersWorkoutDayPreservingAtomicityOnInvalidMutation() {
        WorkoutDay day =
                WorkoutDay.create(
                        ACADEMY_ID,
                        PLAN_ID,
                        "  A  ",
                        "  Peito e Tríceps  ",
                        1,
                        "  Aquecimento no manguito.\nFoco excêntrico.  ",
                        CREATED_AT);

        assertThat(day.getId()).isNotNull();
        assertThat(day.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(day.getWorkoutPlanId()).isEqualTo(PLAN_ID);
        assertThat(day.getDivisionCode()).isEqualTo("A");
        assertThat(day.getTitle()).isEqualTo("Peito e Tríceps");
        assertThat(day.getPosition()).isEqualTo(1);
        assertThat(day.getNotes()).isEqualTo("Aquecimento no manguito.\nFoco excêntrico.");
        assertThat(day.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(day.getUpdatedAt()).isEqualTo(CREATED_AT);

        day.updateDetails("   ", "Peito, Ombro e Tríceps", "   ", UPDATED_AT);
        assertThat(day.getDivisionCode()).isNull();
        assertThat(day.getTitle()).isEqualTo("Peito, Ombro e Tríceps");
        assertThat(day.getNotes()).isNull();
        assertThat(day.getUpdatedAt()).isEqualTo(UPDATED_AT);

        assertThatThrownBy(
                        () ->
                                day.updateDetails(
                                        "B",
                                        "Título\nQuebrado",
                                        "Nota válida",
                                        UPDATED_AT.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(day.getDivisionCode()).isNull();
        assertThat(day.getTitle()).isEqualTo("Peito, Ombro e Tríceps");
        assertThat(day.getNotes()).isNull();
        assertThat(day.getUpdatedAt()).isEqualTo(UPDATED_AT);

        assertThatThrownBy(() -> day.updateDetails("B", "Treino B", null, null))
                .isInstanceOf(NullPointerException.class);

        Instant reorderedAt = UPDATED_AT.plusSeconds(60);
        day.moveToPosition(2, reorderedAt);
        assertThat(day.getPosition()).isEqualTo(2);
        assertThat(day.getUpdatedAt()).isEqualTo(reorderedAt);

        assertThatThrownBy(() -> day.moveToPosition(0, reorderedAt.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> day.moveToPosition(3, null))
                .isInstanceOf(NullPointerException.class);
        assertThat(day.getPosition()).isEqualTo(2);
        assertThat(day.getUpdatedAt()).isEqualTo(reorderedAt);
    }

    @Test
    void rejectsInvalidDivisionCodeTitlePositionControlCharsAndNotes() {
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID, PLAN_ID, "A", "   ", 1, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "A",
                                        "Treino\nA",
                                        1,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "c".repeat(17),
                                        "Treino A",
                                        1,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "A\nB",
                                        "Treino A",
                                        1,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "A",
                                        "t".repeat(121),
                                        1,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "A",
                                        "Treino A",
                                        0,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "A",
                                        "Treino A",
                                        1,
                                        "n".repeat(501),
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID,
                                        PLAN_ID,
                                        "A",
                                        "Treino A",
                                        1,
                                        "Nota\u0000proibida",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () -> WorkoutDay.create(null, PLAN_ID, "A", "Treino A", 1, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutDay.create(
                                        ACADEMY_ID, null, "A", "Treino A", 1, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> WorkoutDay.create(ACADEMY_ID, PLAN_ID, "A", "Treino A", 1, null, null))
                .isInstanceOf(NullPointerException.class);
    }
}

package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutPlanTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CREATOR_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID SOURCE_PLAN_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final Instant CREATED_AT = Instant.parse("2026-12-13T12:00:00Z");
    private static final Instant RELEASED_AT = Instant.parse("2026-12-13T13:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-13T14:00:00Z");
    private static final Instant ARCHIVED_AT = Instant.parse("2026-12-13T15:00:00Z");

    @Test
    void createsDraftTransitionsThroughLifecycleChecksEffectivenessAndEnforcesArchivedImmutability() {
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        ACADEMY_ID,
                        STUDENT_ID,
                        CREATOR_ID,
                        SOURCE_PLAN_ID,
                        "  Hipertrofia ABCD  ",
                        "  Ganho de massa magra  ",
                        "  Progredir carga semanalmente.\nRespeitar descanso.  ",
                        LocalDate.of(2026, 12, 14),
                        LocalDate.of(2027, 2, 14),
                        CREATED_AT);

        assertThat(plan.getId()).isNotNull();
        assertThat(plan.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(plan.getStudentId()).isEqualTo(STUDENT_ID);
        assertThat(plan.getCreatedByUserId()).isEqualTo(CREATOR_ID);
        assertThat(plan.getSourcePlanId()).isEqualTo(SOURCE_PLAN_ID);
        assertThat(plan.getTitle()).isEqualTo("Hipertrofia ABCD");
        assertThat(plan.getGoal()).isEqualTo("Ganho de massa magra");
        assertThat(plan.getNotes()).isEqualTo("Progredir carga semanalmente.\nRespeitar descanso.");
        assertThat(plan.getStatus()).isEqualTo(WorkoutPlanStatus.DRAFT);
        assertThat(plan.isDraft()).isTrue();
        assertThat(plan.isReleased()).isFalse();
        assertThat(plan.isArchived()).isFalse();
        assertThat(plan.isEditable()).isTrue();
        assertThat(plan.getReleasedAt()).isNull();
        assertThat(plan.getArchivedAt()).isNull();
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 20))).isFalse();

        plan.ensureReleasableOn(LocalDate.of(2027, 2, 14));
        assertThatThrownBy(() -> plan.ensureReleasableOn(LocalDate.of(2027, 2, 15)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> plan.ensureReleasableOn(null))
                .isInstanceOf(NullPointerException.class);

        plan.release(RELEASED_AT);
        assertThat(plan.getStatus()).isEqualTo(WorkoutPlanStatus.RELEASED);
        assertThat(plan.isReleased()).isTrue();
        assertThat(plan.isEditable()).isTrue();
        assertThat(plan.getReleasedAt()).isEqualTo(RELEASED_AT);
        assertThat(plan.getArchivedAt()).isNull();
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 13))).isFalse();
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 14))).isTrue();
        assertThat(plan.isEffectiveOn(LocalDate.of(2027, 2, 14))).isTrue();
        assertThat(plan.isEffectiveOn(LocalDate.of(2027, 2, 15))).isFalse();
        assertThatThrownBy(() -> plan.isEffectiveOn(null)).isInstanceOf(NullPointerException.class);

        // Vigência com startsOn == endsOn e com apenas uma extremidade definida
        plan.updateDetails(
                "Vigência Pontual",
                null,
                null,
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 20),
                UPDATED_AT);
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 19))).isFalse();
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 20))).isTrue();
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 21))).isFalse();

        plan.updateDetails("Só Início", null, null, LocalDate.of(2026, 12, 25), null, UPDATED_AT);
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 24))).isFalse();
        assertThat(plan.isEffectiveOn(LocalDate.of(2027, 6, 1))).isTrue();

        plan.updateDetails("Só Fim", null, null, null, LocalDate.of(2026, 12, 31), UPDATED_AT);
        assertThat(plan.isEffectiveOn(LocalDate.of(2026, 12, 1))).isTrue();
        assertThat(plan.isEffectiveOn(LocalDate.of(2027, 1, 1))).isFalse();

        // RELEASED continua editável (TRE-07/TRE-08) e updateDetails inválido preserva estado atomicamente
        plan.updateDetails("Hipertrofia ABCD Revisada", null, "   ", null, null, UPDATED_AT);
        assertThat(plan.getTitle()).isEqualTo("Hipertrofia ABCD Revisada");
        assertThat(plan.getGoal()).isNull();
        assertThat(plan.getNotes()).isNull();
        assertThat(plan.getStartsOn()).isNull();
        assertThat(plan.getEndsOn()).isNull();
        assertThat(plan.getUpdatedAt()).isEqualTo(UPDATED_AT);
        assertThat(plan.isEffectiveOn(LocalDate.of(2027, 5, 1))).isTrue();

        assertThatThrownBy(
                        () ->
                                plan.updateDetails(
                                        "Alteração Inválida",
                                        "Objetivo\nQuebrado",
                                        null,
                                        null,
                                        null,
                                        UPDATED_AT.plusSeconds(5)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(plan.getTitle()).isEqualTo("Hipertrofia ABCD Revisada");
        assertThat(plan.getGoal()).isNull();
        assertThat(plan.getUpdatedAt()).isEqualTo(UPDATED_AT);

        assertThatThrownBy(() -> plan.updateDetails("Título", null, null, null, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> plan.release(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> plan.archive(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> plan.release(UPDATED_AT.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);

        // Arquivamento idempotente e imutabilidade posterior
        plan.archive(ARCHIVED_AT);
        assertThat(plan.isArchived()).isTrue();
        assertThat(plan.isEditable()).isFalse();
        assertThat(plan.getArchivedAt()).isEqualTo(ARCHIVED_AT);
        assertThat(plan.getReleasedAt()).isEqualTo(RELEASED_AT);

        plan.archive(ARCHIVED_AT.plusSeconds(60));
        assertThat(plan.getArchivedAt()).isEqualTo(ARCHIVED_AT);
        assertThat(plan.getUpdatedAt()).isEqualTo(ARCHIVED_AT);

        assertThatThrownBy(
                        () ->
                                plan.updateDetails(
                                        "Tentativa", null, null, null, null, ARCHIVED_AT.plusSeconds(120)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> plan.release(ARCHIVED_AT.plusSeconds(120)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void allowsArchivingDraftDirectlyAndRejectsInvalidFieldsDatesAndNullGuards() {
        WorkoutPlan draft =
                WorkoutPlan.createDraft(
                        ACADEMY_ID,
                        STUDENT_ID,
                        CREATOR_ID,
                        null,
                        "Rascunho Simples",
                        null,
                        null,
                        null,
                        null,
                        CREATED_AT);
        draft.archive(ARCHIVED_AT);
        assertThat(draft.isArchived()).isTrue();
        assertThat(draft.getReleasedAt()).isNull();
        assertThat(draft.getArchivedAt()).isEqualTo(ARCHIVED_AT);

        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "   ",
                                        null,
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha\nQuebrada",
                                        null,
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "a".repeat(121),
                                        null,
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        "g".repeat(201),
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        "Objetivo\nQuebrado",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        "Objetivo\u0000proibido",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        null,
                                        "n".repeat(2001),
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        null,
                                        "Texto\u0000proibido",
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        null,
                                        null,
                                        LocalDate.of(2026, 12, 20),
                                        LocalDate.of(2026, 12, 19),
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        null,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        null,
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        null,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        null,
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        null,
                                        null,
                                        "Ficha",
                                        null,
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                WorkoutPlan.createDraft(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        CREATOR_ID,
                                        null,
                                        "Ficha",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(NullPointerException.class);
    }
}

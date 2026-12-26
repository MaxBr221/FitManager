package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.academy.AcademyPlanLimitService;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

@Tag("unit")
class CustomExerciseServiceTest {

    private static final UUID ACADEMY_ALPHA_ID =
            UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID ACADEMY_BETA_ID =
            UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final AcademyScope PROFESSIONAL_ALPHA =
            new AcademyScope(ACADEMY_ALPHA_ID, Set.of(MembershipRole.PROFESSIONAL));
    private static final AcademyScope STUDENT_ALPHA =
            new AcademyScope(ACADEMY_ALPHA_ID, Set.of(MembershipRole.STUDENT));
    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T11:30:00Z");

    private final ExerciseRepository exerciseRepository = mock(ExerciseRepository.class);
    private final AcademyPlanLimitService planLimitService = mock(AcademyPlanLimitService.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final CustomExerciseService service =
            new CustomExerciseService(exerciseRepository, planLimitService, clock);

    @Test
    void createsAndUpdatesCustomExercisesWithinProfessionalScopeIncludingInactiveDetails() {
        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                        ACADEMY_ALPHA_ID, "Supino Articulado Alpha"))
                .thenReturn(false);
        when(exerciseRepository.saveAndFlush(any(Exercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ExerciseResponse created =
                service.create(
                        PROFESSIONAL_ALPHA,
                        new SaveCustomExerciseCommand(
                                "  Supino Articulado Alpha  ",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                "  Banco próprio da academia.  ",
                                "  https://youtu.be/rT7DgCr-3pg  "));

        assertThat(created.id()).isNotNull();
        assertThat(created.name()).isEqualTo("Supino Articulado Alpha");
        assertThat(created.muscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(created.equipment()).isEqualTo(Equipment.MACHINE);
        assertThat(created.description()).isEqualTo("Banco próprio da academia.");
        assertThat(created.videoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(created.origin()).isEqualTo(ExerciseOrigin.CUSTOM);
        assertThat(created.active()).isTrue();
        assertThat(created.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(created.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(created.deactivatedAt()).isNull();

        Exercise customInactive =
                Exercise.createCustom(
                        ACADEMY_ALPHA_ID,
                        "Remada Antiga Alpha",
                        MuscleGroup.BACK,
                        Equipment.CABLE,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(120));
        Instant deactivatedAt = FIXED_NOW.minusSeconds(60);
        customInactive.deactivate(deactivatedAt);

        when(exerciseRepository.findReadableById(customInactive.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(customInactive));
        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedNameAndIdNot(
                        ACADEMY_ALPHA_ID, "Remada Atualizada Alpha", customInactive.getId()))
                .thenReturn(false);

        ExerciseResponse updated =
                service.update(
                        PROFESSIONAL_ALPHA,
                        customInactive.getId(),
                        new SaveCustomExerciseCommand(
                                "  Remada Atualizada Alpha  ",
                                MuscleGroup.BACK,
                                Equipment.MACHINE,
                                "  Polia baixa ajustada. ",
                                "https://vimeo.com/123456789?share=copy"));

        assertThat(updated.id()).isEqualTo(customInactive.getId());
        assertThat(updated.name()).isEqualTo("Remada Atualizada Alpha");
        assertThat(updated.equipment()).isEqualTo(Equipment.MACHINE);
        assertThat(updated.description()).isEqualTo("Polia baixa ajustada.");
        assertThat(updated.videoUrl()).isEqualTo("https://player.vimeo.com/video/123456789");
        assertThat(updated.origin()).isEqualTo(ExerciseOrigin.CUSTOM);
        assertThat(updated.active()).isFalse();
        assertThat(updated.deactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(updated.updatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void enforcesProfessionalRoleAndRejectsDuplicateNamesPreCheckAndConcurrentConstraint() {
        SaveCustomExerciseCommand command =
                new SaveCustomExerciseCommand(
                        "Supino Alpha", MuscleGroup.CHEST, Equipment.MACHINE, "Desc", null);

        assertThatThrownBy(() -> service.create(STUDENT_ALPHA, command))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.update(STUDENT_ALPHA, UUID.randomUUID(), command))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(exerciseRepository);

        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                        ACADEMY_ALPHA_ID, "Supino Alpha"))
                .thenReturn(true);
        assertThatThrownBy(() -> service.create(PROFESSIONAL_ALPHA, command))
                .isInstanceOf(ConflictException.class);
        verify(exerciseRepository, never()).saveAndFlush(any());

        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                        ACADEMY_ALPHA_ID, "Supino Alpha"))
                .thenReturn(false);
        DataIntegrityViolationException concurrentUniqueEx =
                new DataIntegrityViolationException(
                        "duplicate",
                        new SQLException(
                                "duplicate key value violates unique constraint"
                                        + " \"uq_exercises_academy_name\"",
                                "23505"));
        when(exerciseRepository.saveAndFlush(any(Exercise.class))).thenThrow(concurrentUniqueEx);
        assertThatThrownBy(() -> service.create(PROFESSIONAL_ALPHA, command))
                .isInstanceOf(ConflictException.class);

        Exercise owned =
                Exercise.createCustom(
                        ACADEMY_ALPHA_ID,
                        "Original Alpha",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Original desc.",
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(owned.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(owned));
        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedNameAndIdNot(
                        ACADEMY_ALPHA_ID, "Supino Alpha", owned.getId()))
                .thenReturn(true);
        assertThatThrownBy(() -> service.update(PROFESSIONAL_ALPHA, owned.getId(), command))
                .isInstanceOf(ConflictException.class);
        assertThat(owned.getName()).isEqualTo("Original Alpha");
        assertThat(owned.getEquipment()).isEqualTo(Equipment.BARBELL);

        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedNameAndIdNot(
                        ACADEMY_ALPHA_ID, "Supino Alpha", owned.getId()))
                .thenReturn(false);
        assertThatThrownBy(() -> service.update(PROFESSIONAL_ALPHA, owned.getId(), command))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void blocksMutatingGlobalWith403AndForeignOrMissingCustomWith404AndValidatesDomainRules() {
        SaveCustomExerciseCommand validCommand =
                new SaveCustomExerciseCommand(
                        "Nome Novo", MuscleGroup.CHEST, Equipment.BARBELL, null, null);

        Exercise globalExercise =
                Exercise.createGlobal(
                        "Supino Padrão",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(globalExercise.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(globalExercise));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        PROFESSIONAL_ALPHA,
                                        globalExercise.getId(),
                                        validCommand))
                .isInstanceOf(ForbiddenException.class);

        Exercise leakedForeignCustom =
                Exercise.createCustom(
                        ACADEMY_BETA_ID,
                        "Custom Beta",
                        MuscleGroup.BACK,
                        Equipment.CABLE,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(leakedForeignCustom.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(leakedForeignCustom));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        PROFESSIONAL_ALPHA,
                                        leakedForeignCustom.getId(),
                                        validCommand))
                .isInstanceOf(ResourceNotFoundException.class);

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(exerciseRepository.findReadableById(missingId, ACADEMY_ALPHA_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(PROFESSIONAL_ALPHA, missingId, validCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício não encontrado.");

        Exercise owned =
                Exercise.createCustom(
                        ACADEMY_ALPHA_ID,
                        "Custom Alpha",
                        MuscleGroup.CORE,
                        Equipment.BODYWEIGHT,
                        "Descrição intacta.",
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(owned.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(owned));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        PROFESSIONAL_ALPHA,
                                        owned.getId(),
                                        new SaveCustomExerciseCommand(
                                                "Custom Alterado",
                                                MuscleGroup.CORE,
                                                Equipment.BODYWEIGHT,
                                                null,
                                                "https://evil.com/embed/rT7DgCr-3pg")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(owned.getName()).isEqualTo("Custom Alpha");
        assertThat(owned.getDescription()).isEqualTo("Descrição intacta.");

        verify(exerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsNullArgumentsAndRethrowsUnrelatedConstraintViolations() {
        SaveCustomExerciseCommand validCommand =
                new SaveCustomExerciseCommand(
                        "Custom Alpha", MuscleGroup.CORE, Equipment.BODYWEIGHT, null, null);

        assertThatThrownBy(() -> service.create(null, validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.create(PROFESSIONAL_ALPHA, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(null, UUID.randomUUID(), validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(PROFESSIONAL_ALPHA, null, validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(PROFESSIONAL_ALPHA, UUID.randomUUID(), null))
                .isInstanceOf(NullPointerException.class);

        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                        ACADEMY_ALPHA_ID, "Custom Alpha"))
                .thenReturn(false);
        DataIntegrityViolationException unrelatedEx =
                new DataIntegrityViolationException("other failure", new SQLException("other", "23514"));
        when(exerciseRepository.saveAndFlush(any(Exercise.class))).thenThrow(unrelatedEx);

        assertThatThrownBy(() -> service.create(PROFESSIONAL_ALPHA, validCommand))
                .isSameAs(unrelatedEx);

        Exercise owned =
                Exercise.createCustom(
                        ACADEMY_ALPHA_ID,
                        "Custom Update Error",
                        MuscleGroup.CORE,
                        Equipment.BODYWEIGHT,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(owned.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(owned));
        when(exerciseRepository.existsCustomByAcademyIdAndNormalizedNameAndIdNot(
                        ACADEMY_ALPHA_ID, "Custom Alpha", owned.getId()))
                .thenReturn(false);
        assertThatThrownBy(() -> service.update(PROFESSIONAL_ALPHA, owned.getId(), validCommand))
                .isSameAs(unrelatedEx);
    }

    @Test
    void deactivatesAndReactivatesCustomExerciseIdempotentlyEnforcingRoleAndIsolation() {
        Exercise custom =
                Exercise.createCustom(
                        ACADEMY_ALPHA_ID,
                        "Agachamento Ciclo Alpha",
                        MuscleGroup.QUADRICEPS,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(120));
        when(exerciseRepository.findReadableById(custom.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(custom));
        when(exerciseRepository.saveAndFlush(any(Exercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ExerciseResponse deactivated = service.deactivate(PROFESSIONAL_ALPHA, custom.getId());
        assertThat(deactivated.active()).isFalse();
        assertThat(deactivated.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(deactivated.updatedAt()).isEqualTo(FIXED_NOW);

        Instant later = FIXED_NOW.plusSeconds(300);
        CustomExerciseService laterService =
                new CustomExerciseService(
                        exerciseRepository, planLimitService, Clock.fixed(later, ZoneOffset.UTC));
        ExerciseResponse idempotentDeactivate =
                laterService.deactivate(PROFESSIONAL_ALPHA, custom.getId());
        assertThat(idempotentDeactivate.active()).isFalse();
        assertThat(idempotentDeactivate.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(idempotentDeactivate.updatedAt()).isEqualTo(FIXED_NOW);

        ExerciseResponse reactivated =
                laterService.reactivate(PROFESSIONAL_ALPHA, custom.getId());
        assertThat(reactivated.active()).isTrue();
        assertThat(reactivated.deactivatedAt()).isNull();
        assertThat(reactivated.updatedAt()).isEqualTo(later);

        ExerciseResponse idempotentReactivate = service.reactivate(PROFESSIONAL_ALPHA, custom.getId());
        assertThat(idempotentReactivate.active()).isTrue();
        assertThat(idempotentReactivate.deactivatedAt()).isNull();
        assertThat(idempotentReactivate.updatedAt()).isEqualTo(later);

        assertThatThrownBy(() -> service.deactivate(STUDENT_ALPHA, custom.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reactivate(STUDENT_ALPHA, custom.getId()))
                .isInstanceOf(ForbiddenException.class);

        Exercise globalExercise =
                Exercise.createGlobal(
                        "Supino Padrão",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(globalExercise.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(globalExercise));
        assertThatThrownBy(() -> service.deactivate(PROFESSIONAL_ALPHA, globalExercise.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reactivate(PROFESSIONAL_ALPHA, globalExercise.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThat(globalExercise.isActive()).isTrue();
        verify(exerciseRepository, never()).saveAndFlush(globalExercise);

        Exercise leakedForeignCustom =
                Exercise.createCustom(
                        ACADEMY_BETA_ID,
                        "Custom Beta Vazado",
                        MuscleGroup.BACK,
                        Equipment.CABLE,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(leakedForeignCustom.getId(), ACADEMY_ALPHA_ID))
                .thenReturn(Optional.of(leakedForeignCustom));
        assertThatThrownBy(
                        () -> service.deactivate(PROFESSIONAL_ALPHA, leakedForeignCustom.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(
                        () -> service.reactivate(PROFESSIONAL_ALPHA, leakedForeignCustom.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(leakedForeignCustom.isActive()).isTrue();
        verify(exerciseRepository, never()).saveAndFlush(leakedForeignCustom);

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(exerciseRepository.findReadableById(missingId, ACADEMY_ALPHA_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deactivate(PROFESSIONAL_ALPHA, missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício não encontrado.");
        assertThatThrownBy(() -> service.reactivate(PROFESSIONAL_ALPHA, missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício não encontrado.");

        assertThatThrownBy(() -> service.deactivate(null, custom.getId()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.deactivate(PROFESSIONAL_ALPHA, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reactivate(null, custom.getId()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reactivate(PROFESSIONAL_ALPHA, null))
                .isInstanceOf(NullPointerException.class);
    }
}

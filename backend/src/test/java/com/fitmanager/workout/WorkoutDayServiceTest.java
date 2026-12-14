package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.TestPasswordHashes;
import java.lang.reflect.RecordComponent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutDayServiceTest {

    private static final UUID ACTOR_USER_ID =
            UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T10:30:00Z");

    private final WorkoutPlanRepository workoutPlanRepository = mock(WorkoutPlanRepository.class);
    private final WorkoutDayRepository workoutDayRepository = mock(WorkoutDayRepository.class);
    private final PrescribedExerciseRepository prescribedExerciseRepository =
            mock(PrescribedExerciseRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final WorkoutDayService service =
            new WorkoutDayService(
                    workoutPlanRepository,
                    workoutDayRepository,
                    prescribedExerciseRepository,
                    studentRepository,
                    membershipRepository,
                    clock);

    @Test
    void listsOrderedDaysIncludingArchivedPlansWithoutExposingAcademyId() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        WorkoutPlan archivedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        UUID.randomUUID(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Arquivada",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(600));
        archivedPlan.archive(FIXED_NOW.minusSeconds(300));

        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId,
                        archivedPlan.getId(),
                        "A",
                        "Peito e Tríceps",
                        1,
                        "Obs A",
                        FIXED_NOW.minusSeconds(500));
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId,
                        archivedPlan.getId(),
                        "B",
                        "Costas e Bíceps",
                        2,
                        null,
                        FIXED_NOW.minusSeconds(400));

        when(workoutPlanRepository.findByIdAndAcademyId(archivedPlan.getId(), academyId))
                .thenReturn(Optional.of(archivedPlan));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        archivedPlan.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));

        List<WorkoutDayResponse> listed = service.list(professionalScope, archivedPlan.getId());

        assertThat(listed).hasSize(2);
        assertThat(listed.get(0).id()).isEqualTo(dayA.getId());
        assertThat(listed.get(0).workoutPlanId()).isEqualTo(archivedPlan.getId());
        assertThat(listed.get(0).divisionCode()).isEqualTo("A");
        assertThat(listed.get(0).title()).isEqualTo("Peito e Tríceps");
        assertThat(listed.get(0).position()).isEqualTo(1);
        assertThat(listed.get(0).notes()).isEqualTo("Obs A");
        assertThat(listed.get(1).id()).isEqualTo(dayB.getId());
        assertThat(listed.get(1).position()).isEqualTo(2);
        assertThat(WorkoutDayResponse.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .doesNotContain("academyId");
    }

    @Test
    void createsUpdatesReordersAndDeletesDaysForDraftAndReleasedPlans() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User pendingUser =
                User.createPendingActivation(
                        "Aluno Pendente", "pendente.day@fitmanager.com", false, initialCreatedAt);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        pendingUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        pendingUser.getId(),
                        pendingUser.getName(),
                        pendingUser.getEmail(),
                        null,
                        initialCreatedAt);

        WorkoutPlan releasedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia ABC",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        releasedPlan.release(initialCreatedAt.plusSeconds(60));

        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(releasedPlan.getId(), academyId))
                .thenReturn(Optional.of(releasedPlan));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutDayRepository.saveAndFlush(any(WorkoutDay.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(workoutDayRepository.saveAllAndFlush(any()))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1) Criar primeira divisão (position = 1)
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        releasedPlan.getId(), academyId))
                .thenReturn(List.of());

        WorkoutDayResponse createdFirst =
                service.create(
                        professionalScope,
                        releasedPlan.getId(),
                        new SaveWorkoutDayCommand("  A  ", "  Peito e Tríceps  ", "  Foco carga  "));

        assertThat(createdFirst.id()).isNotNull();
        assertThat(createdFirst.workoutPlanId()).isEqualTo(releasedPlan.getId());
        assertThat(createdFirst.divisionCode()).isEqualTo("A");
        assertThat(createdFirst.title()).isEqualTo("Peito e Tríceps");
        assertThat(createdFirst.position()).isEqualTo(1);
        assertThat(createdFirst.notes()).isEqualTo("Foco carga");
        assertThat(createdFirst.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(createdFirst.updatedAt()).isEqualTo(FIXED_NOW);

        // 2) Criar segunda divisão sequencialmente (position = 2) sem divisionCode nem notes
        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId,
                        releasedPlan.getId(),
                        "A",
                        "Peito e Tríceps",
                        1,
                        "Foco carga",
                        initialCreatedAt);
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        releasedPlan.getId(), academyId))
                .thenReturn(List.of(dayA));

        WorkoutDayResponse createdSecond =
                service.create(
                        professionalScope,
                        releasedPlan.getId(),
                        new SaveWorkoutDayCommand("   ", "Costas e Bíceps", null));

        assertThat(createdSecond.divisionCode()).isNull();
        assertThat(createdSecond.title()).isEqualTo("Costas e Bíceps");
        assertThat(createdSecond.position()).isEqualTo(2);
        assertThat(createdSecond.notes()).isNull();

        // Criar divisão também em ficha DRAFT
        WorkoutPlan draftPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Rascunho",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(draftPlan));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(draftPlan.getId(), academyId))
                .thenReturn(List.of());
        WorkoutDayResponse createdInDraft =
                service.create(
                        professionalScope,
                        draftPlan.getId(),
                        new SaveWorkoutDayCommand("U", "Único", null));
        assertThat(createdInDraft.workoutPlanId()).isEqualTo(draftPlan.getId());
        assertThat(createdInDraft.position()).isEqualTo(1);

        // 3) Editar divisão preservando position e limpando divisionCode/notes
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayA.getId(), releasedPlan.getId(), academyId))
                .thenReturn(Optional.of(dayA));

        WorkoutDayResponse updated =
                service.update(
                        professionalScope,
                        releasedPlan.getId(),
                        dayA.getId(),
                        new SaveWorkoutDayCommand(null, "  Superiores Completo  ", "   "));

        assertThat(updated.id()).isEqualTo(dayA.getId());
        assertThat(updated.position()).isEqualTo(1);
        assertThat(updated.divisionCode()).isNull();
        assertThat(updated.title()).isEqualTo("Superiores Completo");
        assertThat(updated.notes()).isNull();
        assertThat(updated.createdAt()).isEqualTo(initialCreatedAt);
        assertThat(updated.updatedAt()).isEqualTo(FIXED_NOW);

        // 4) Reordenar divisões atomicamente [C, A, B] -> posições 1, 2, 3
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId,
                        releasedPlan.getId(),
                        "B",
                        "Costas",
                        2,
                        null,
                        initialCreatedAt);
        WorkoutDay dayC =
                WorkoutDay.create(
                        academyId,
                        releasedPlan.getId(),
                        "C",
                        "Inferiores",
                        3,
                        null,
                        initialCreatedAt);
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        releasedPlan.getId(), academyId))
                .thenReturn(List.of(dayA, dayB, dayC));

        List<WorkoutDayResponse> reordered =
                service.reorder(
                        professionalScope,
                        releasedPlan.getId(),
                        new ReorderWorkoutDaysCommand(
                                List.of(dayC.getId(), dayA.getId(), dayB.getId())));

        assertThat(reordered)
                .extracting(WorkoutDayResponse::id)
                .containsExactly(dayC.getId(), dayA.getId(), dayB.getId());
        assertThat(reordered).extracting(WorkoutDayResponse::position).containsExactly(1, 2, 3);
        assertThat(dayC.getPosition()).isEqualTo(1);
        assertThat(dayA.getPosition()).isEqualTo(2);
        assertThat(dayB.getPosition()).isEqualTo(3);

        // Sem alterações quando a ordem já coincide
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        releasedPlan.getId(), academyId))
                .thenReturn(List.of(dayC, dayA, dayB));
        List<WorkoutDayResponse> unchangedOrder =
                service.reorder(
                        professionalScope,
                        releasedPlan.getId(),
                        new ReorderWorkoutDaysCommand(
                                List.of(dayC.getId(), dayA.getId(), dayB.getId())));
        assertThat(unchangedOrder).extracting(WorkoutDayResponse::position).containsExactly(1, 2, 3);

        // 5) Excluir divisão C (pos 1) recompactando A -> 1 e B -> 2
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayC.getId(), releasedPlan.getId(), academyId))
                .thenReturn(Optional.of(dayC));
        when(prescribedExerciseRepository.existsByWorkoutDayIdAndAcademyId(dayC.getId(), academyId))
                .thenReturn(false);
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        releasedPlan.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));

        service.delete(professionalScope, releasedPlan.getId(), dayC.getId());

        verify(workoutDayRepository).delete(dayC);
        verify(workoutDayRepository).flush();
        assertThat(dayA.getPosition()).isEqualTo(1);
        assertThat(dayB.getPosition()).isEqualTo(2);
    }

    @Test
    void enforcesSecurityGuardsNotFoundArchivedStudentEligibilityExercisesAndReorderValidation() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentOnlyScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        UUID planId = UUID.randomUUID();
        UUID dayId = UUID.randomUUID();
        SaveWorkoutDayCommand validSave = new SaveWorkoutDayCommand("A", "Superiores", null);
        ReorderWorkoutDaysCommand validReorder = new ReorderWorkoutDaysCommand(List.of(dayId));

        // Nulidades de construtor e WorkoutDayResponse.from
        assertThatThrownBy(
                        () ->
                                new WorkoutDayService(
                                        null,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutDayService(
                                        workoutPlanRepository,
                                        null,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutDayService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        null,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutDayService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        null,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutDayService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        null,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutDayService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WorkoutDayResponse.from(null))
                .isInstanceOf(NullPointerException.class);

        // Escopo ausente ou sem PROFESSIONAL -> 403 em todas as operações
        assertThatThrownBy(() -> service.list(studentOnlyScope, planId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(null, planId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.create(studentOnlyScope, planId, validSave))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.create(null, planId, validSave))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.update(studentOnlyScope, planId, dayId, validSave))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reorder(studentOnlyScope, planId, validReorder))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete(studentOnlyScope, planId, dayId))
                .isInstanceOf(ForbiddenException.class);

        // Nulidades de parâmetros
        assertThatThrownBy(() -> service.list(professionalScope, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.create(professionalScope, null, validSave))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.create(professionalScope, planId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, null, dayId, validSave))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, planId, null, validSave))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, planId, dayId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reorder(professionalScope, null, validReorder))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reorder(professionalScope, planId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.delete(professionalScope, null, dayId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.delete(professionalScope, planId, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(
                workoutPlanRepository,
                workoutDayRepository,
                prescribedExerciseRepository,
                studentRepository,
                membershipRepository);

        // Ficha inexistente/de outra academia -> 404 uniforme
        when(workoutPlanRepository.findByIdAndAcademyId(planId, academyId))
                .thenReturn(Optional.empty());
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(planId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.list(professionalScope, planId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
        assertThatThrownBy(() -> service.create(professionalScope, planId, validSave))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
        assertThatThrownBy(() -> service.update(professionalScope, planId, dayId, validSave))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
        assertThatThrownBy(() -> service.reorder(professionalScope, planId, validReorder))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
        assertThatThrownBy(() -> service.delete(professionalScope, planId, dayId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");

        // Ficha ARCHIVED bloqueia todas as mutações (422)
        WorkoutPlan archivedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        UUID.randomUUID(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Arquivada",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        archivedPlan.archive(FIXED_NOW.minusSeconds(100));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(archivedPlan.getId(), academyId))
                .thenReturn(Optional.of(archivedPlan));
        assertThatThrownBy(
                        () -> service.create(professionalScope, archivedPlan.getId(), validSave))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser alterada.");
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope, archivedPlan.getId(), dayId, validSave))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser alterada.");
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope, archivedPlan.getId(), validReorder))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser alterada.");
        assertThatThrownBy(
                        () -> service.delete(professionalScope, archivedPlan.getId(), dayId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser alterada.");

        // Aluno inativo bloqueia mutações (422)
        User inactiveUser =
                User.createActive(
                        "Aluno Inativo",
                        "inativo.day@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership studentMembership =
                UserAcademyMembership.grant(
                        inactiveUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student studentOfInactiveUser =
                Student.register(
                        academyId,
                        studentMembership.getId(),
                        inactiveUser.getId(),
                        inactiveUser.getName(),
                        inactiveUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan draftPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        studentOfInactiveUser.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Ativa",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(draftPlan));
        when(studentRepository.findByIdAndAcademyId(studentOfInactiveUser.getId(), academyId))
                .thenReturn(Optional.of(studentOfInactiveUser));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        studentMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(studentMembership));
        assertThatThrownBy(() -> service.create(professionalScope, draftPlan.getId(), validSave))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite alterar ficha de treino.");
        assertThatThrownBy(
                        () -> service.reorder(professionalScope, draftPlan.getId(), validReorder))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite alterar ficha de treino.");
        assertThatThrownBy(() -> service.delete(professionalScope, draftPlan.getId(), dayId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite alterar ficha de treino.");

        // Vínculo inativo e academia desativada também bloqueiam mutações (422)
        User activeForMembershipCheck =
                User.createActive(
                        "Aluno Vínculo Inativo",
                        "vinculo.inativo.day@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership deactivatedMembership =
                UserAcademyMembership.grant(
                        activeForMembershipCheck,
                        academy,
                        MembershipRole.STUDENT,
                        initialCreatedAt);
        deactivatedMembership.deactivate(FIXED_NOW.minusSeconds(50));
        Student studentWithInactiveMembership =
                Student.register(
                        academyId,
                        deactivatedMembership.getId(),
                        activeForMembershipCheck.getId(),
                        activeForMembershipCheck.getName(),
                        activeForMembershipCheck.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planOfInactiveMembership =
                WorkoutPlan.createDraft(
                        academyId,
                        studentWithInactiveMembership.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Vínculo Inativo",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        planOfInactiveMembership.getId(), academyId))
                .thenReturn(Optional.of(planOfInactiveMembership));
        when(studentRepository.findByIdAndAcademyId(
                        studentWithInactiveMembership.getId(), academyId))
                .thenReturn(Optional.of(studentWithInactiveMembership));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        deactivatedMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(deactivatedMembership));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        planOfInactiveMembership.getId(),
                                        dayId,
                                        validSave))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não permite alterar ficha de treino.");

        Academy deactivatedAcademy =
                Academy.create("Academia Desativada", null, null, null, initialCreatedAt);
        deactivatedAcademy.deactivate(FIXED_NOW.minusSeconds(30));
        AcademyScope deactivatedAcademyScope =
                new AcademyScope(deactivatedAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        UserAcademyMembership membershipInDeactivatedAcademy =
                UserAcademyMembership.grant(
                        activeForMembershipCheck,
                        deactivatedAcademy,
                        MembershipRole.STUDENT,
                        initialCreatedAt);
        Student studentInDeactivatedAcademy =
                Student.register(
                        deactivatedAcademy.getId(),
                        membershipInDeactivatedAcademy.getId(),
                        activeForMembershipCheck.getId(),
                        activeForMembershipCheck.getName(),
                        activeForMembershipCheck.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planInDeactivatedAcademy =
                WorkoutPlan.createDraft(
                        deactivatedAcademy.getId(),
                        studentInDeactivatedAcademy.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Academia Desativada",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        planInDeactivatedAcademy.getId(), deactivatedAcademy.getId()))
                .thenReturn(Optional.of(planInDeactivatedAcademy));
        when(studentRepository.findByIdAndAcademyId(
                        studentInDeactivatedAcademy.getId(), deactivatedAcademy.getId()))
                .thenReturn(Optional.of(studentInDeactivatedAcademy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipInDeactivatedAcademy.getId(),
                        deactivatedAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(membershipInDeactivatedAcademy));
        assertThatThrownBy(
                        () ->
                                service.create(
                                        deactivatedAcademyScope,
                                        planInDeactivatedAcademy.getId(),
                                        validSave))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite alterar fichas de treino.");

        // Ativar aluno/conta para validar erros de divisão ausente, exercício vinculado e reordenação
        User activeUser =
                User.createActive(
                        "Aluno Ativo",
                        "ativo.day@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student activeStudent =
                Student.register(
                        academyId,
                        activeMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan activePlan =
                WorkoutPlan.createDraft(
                        academyId,
                        activeStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Editável",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(activePlan.getId(), academyId))
                .thenReturn(Optional.of(activePlan));
        when(studentRepository.findByIdAndAcademyId(activeStudent.getId(), academyId))
                .thenReturn(Optional.of(activeStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));

        // Divisão ausente ou de outra ficha -> 404 uniforme
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayId, activePlan.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () -> service.update(professionalScope, activePlan.getId(), dayId, validSave))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Divisão de treino não encontrada.");
        assertThatThrownBy(() -> service.delete(professionalScope, activePlan.getId(), dayId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Divisão de treino não encontrada.");

        // Divisão com exercício prescrito bloqueia DELETE (422)
        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId, activePlan.getId(), "A", "Peito", 1, null, initialCreatedAt);
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId, activePlan.getId(), "B", "Costas", 2, null, initialCreatedAt);
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayA.getId(), activePlan.getId(), academyId))
                .thenReturn(Optional.of(dayA));
        when(prescribedExerciseRepository.existsByWorkoutDayIdAndAcademyId(dayA.getId(), academyId))
                .thenReturn(true);
        assertThatThrownBy(
                        () -> service.delete(professionalScope, activePlan.getId(), dayA.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "Divisão de treino possui exercícios prescritos vinculados e não pode ser"
                                + " removida.");

        // Reordenação inválida: duplicado, incompleto ou ID estranho à ficha -> 422
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(activePlan.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        activePlan.getId(),
                                        new ReorderWorkoutDaysCommand(
                                                List.of(dayA.getId(), dayA.getId()))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Lista de divisões para reordenação contém identificadores duplicados.");
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        activePlan.getId(),
                                        new ReorderWorkoutDaysCommand(List.of(dayA.getId()))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "Reordenação deve conter exatamente todas as divisões da ficha de treino.");
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        activePlan.getId(),
                                        new ReorderWorkoutDaysCommand(
                                                List.of(dayA.getId(), UUID.randomUUID()))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "Reordenação deve conter exatamente todas as divisões da ficha de treino.");

        // Controle inválido no SaveWorkoutDayCommand -> 422 sem persistir
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(activePlan.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));
        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        activePlan.getId(),
                                        new SaveWorkoutDayCommand("A\nB", "Peito", null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        activePlan.getId(),
                                        dayA.getId(),
                                        new SaveWorkoutDayCommand("A", "Peito", "Obs\u0000")))
                .isInstanceOf(BusinessRuleException.class);

        verify(workoutDayRepository, never()).saveAndFlush(any());
        verify(workoutDayRepository, never()).saveAllAndFlush(any());
        verify(workoutDayRepository, never()).delete(any());
    }
}

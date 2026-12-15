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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

@Tag("unit")
class WorkoutPlanServiceTest {

    private static final UUID ACTOR_USER_ID =
            UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T14:00:00Z");

    private final WorkoutPlanRepository workoutPlanRepository = mock(WorkoutPlanRepository.class);
    private final WorkoutDayRepository workoutDayRepository = mock(WorkoutDayRepository.class);
    private final PrescribedExerciseRepository prescribedExerciseRepository =
            mock(PrescribedExerciseRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final WorkoutPlanService service =
            new WorkoutPlanService(
                    workoutPlanRepository,
                    workoutDayRepository,
                    prescribedExerciseRepository,
                    studentRepository,
                    membershipRepository,
                    clock);

    @Test
    void createsDraftPlanForActiveOrPendingStudentWithinProfessionalScopeWithoutExposingAcademyId() {
        Academy academy = Academy.create("Academia Alpha", null, null, null, FIXED_NOW.minusSeconds(600));
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User activeUser =
                User.createActive(
                        "Aluno Ativo",
                        "ativo@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, FIXED_NOW.minusSeconds(300));
        Student activeStudent =
                Student.register(
                        academyId,
                        activeMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(300));

        when(studentRepository.findByIdAndAcademyId(activeStudent.getId(), academyId))
                .thenReturn(Optional.of(activeStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));
        when(workoutPlanRepository.saveAndFlush(any(WorkoutPlan.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LocalDate startsOn = LocalDate.of(2026, 12, 15);
        LocalDate endsOn = LocalDate.of(2027, 2, 15);
        WorkoutPlanResponse created =
                service.create(
                        professionalScope,
                        ACTOR_USER_ID,
                        activeStudent.getId(),
                        new SaveWorkoutPlanCommand(
                                "  Hipertrofia AB  ",
                                "  Ganho de massa  ",
                                "  Observação linha 1\n  Observação linha 2  ",
                                startsOn,
                                endsOn));

        assertThat(created.id()).isNotNull();
        assertThat(created.studentId()).isEqualTo(activeStudent.getId());
        assertThat(created.createdByUserId()).isEqualTo(ACTOR_USER_ID);
        assertThat(created.sourcePlanId()).isNull();
        assertThat(created.title()).isEqualTo("Hipertrofia AB");
        assertThat(created.goal()).isEqualTo("Ganho de massa");
        assertThat(created.notes()).isEqualTo("Observação linha 1\n  Observação linha 2");
        assertThat(created.status()).isEqualTo(WorkoutPlanStatus.DRAFT);
        assertThat(created.startsOn()).isEqualTo(startsOn);
        assertThat(created.endsOn()).isEqualTo(endsOn);
        assertThat(created.releasedAt()).isNull();
        assertThat(created.archivedAt()).isNull();
        assertThat(created.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(created.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(WorkoutPlanResponse.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .doesNotContain("academyId");

        ArgumentCaptor<WorkoutPlan> captor = ArgumentCaptor.forClass(WorkoutPlan.class);
        verify(workoutPlanRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getAcademyId()).isEqualTo(academyId);

        User pendingUser =
                User.createPendingActivation(
                        "Aluno Pendente",
                        "pendente@fitmanager.com",
                        false,
                        FIXED_NOW.minusSeconds(300));
        UserAcademyMembership pendingMembership =
                UserAcademyMembership.grant(
                        pendingUser, academy, MembershipRole.STUDENT, FIXED_NOW.minusSeconds(200));
        Student pendingStudent =
                Student.register(
                        academyId,
                        pendingMembership.getId(),
                        pendingUser.getId(),
                        pendingUser.getName(),
                        pendingUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(200));

        when(studentRepository.findByIdAndAcademyId(pendingStudent.getId(), academyId))
                .thenReturn(Optional.of(pendingStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        pendingMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(pendingMembership));

        LocalDate singleDay = LocalDate.of(2026, 12, 20);
        WorkoutPlanResponse pendingCreated =
                service.create(
                        professionalScope,
                        ACTOR_USER_ID,
                        pendingStudent.getId(),
                        new SaveWorkoutPlanCommand(
                                "Adaptação Inicial", null, null, singleDay, singleDay));

        assertThat(pendingCreated.studentId()).isEqualTo(pendingStudent.getId());
        assertThat(pendingCreated.status()).isEqualTo(WorkoutPlanStatus.DRAFT);
        assertThat(pendingCreated.startsOn()).isEqualTo(singleDay);
        assertThat(pendingCreated.endsOn()).isEqualTo(singleDay);
    }

    @Test
    void rejectsCreationWhenScopeStudentMembershipUserAcademyOrDomainPayloadIsInvalid() {
        Academy academy = Academy.create("Academia Alpha", null, null, null, FIXED_NOW.minusSeconds(600));
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentOnlyScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        UUID unknownStudentId = UUID.randomUUID();
        SaveWorkoutPlanCommand validCommand =
                new SaveWorkoutPlanCommand("Ficha A", null, null, null, null);

        assertThatThrownBy(
                        () ->
                                service.create(
                                        studentOnlyScope,
                                        ACTOR_USER_ID,
                                        unknownStudentId,
                                        validCommand))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () -> service.create(null, ACTOR_USER_ID, unknownStudentId, validCommand))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(studentRepository, membershipRepository, workoutPlanRepository);

        when(studentRepository.findByIdAndAcademyId(unknownStudentId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        unknownStudentId,
                                        validCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");
        verifyNoInteractions(membershipRepository, workoutPlanRepository);

        User inactiveMembershipUser =
                User.createActive(
                        "Aluno Inativo",
                        "inativo@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(
                        inactiveMembershipUser,
                        academy,
                        MembershipRole.STUDENT,
                        FIXED_NOW.minusSeconds(300));
        inactiveMembership.deactivate(FIXED_NOW.minusSeconds(100));
        Student inactiveMembershipStudent =
                Student.register(
                        academyId,
                        inactiveMembership.getId(),
                        inactiveMembershipUser.getId(),
                        inactiveMembershipUser.getName(),
                        inactiveMembershipUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(300));

        when(studentRepository.findByIdAndAcademyId(inactiveMembershipStudent.getId(), academyId))
                .thenReturn(Optional.of(inactiveMembershipStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        inactiveMembershipStudent.getId(),
                                        validCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveMembership));
        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        inactiveMembershipStudent.getId(),
                                        validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não permite criar ficha de treino.");

        User deactivatedUser =
                User.createActive(
                        "Conta Desativada",
                        "desativada@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        deactivatedUser.deactivate();
        UserAcademyMembership membershipOfDeactivatedUser =
                UserAcademyMembership.grant(
                        deactivatedUser, academy, MembershipRole.STUDENT, FIXED_NOW.minusSeconds(300));
        Student studentWithDeactivatedUser =
                Student.register(
                        academyId,
                        membershipOfDeactivatedUser.getId(),
                        deactivatedUser.getId(),
                        deactivatedUser.getName(),
                        deactivatedUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(300));

        when(studentRepository.findByIdAndAcademyId(studentWithDeactivatedUser.getId(), academyId))
                .thenReturn(Optional.of(studentWithDeactivatedUser));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipOfDeactivatedUser.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membershipOfDeactivatedUser));
        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        studentWithDeactivatedUser.getId(),
                                        validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite criar ficha de treino.");

        Academy deactivatedAcademy =
                Academy.create("Academia Desativada", null, null, null, FIXED_NOW.minusSeconds(600));
        deactivatedAcademy.deactivate(FIXED_NOW.minusSeconds(50));
        AcademyScope deactivatedAcademyScope =
                new AcademyScope(deactivatedAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        User activeUser =
                User.createActive(
                        "Aluno Academia Inativa",
                        "academiainativa@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membershipInDeactivatedAcademy =
                UserAcademyMembership.grant(
                        activeUser,
                        deactivatedAcademy,
                        MembershipRole.STUDENT,
                        FIXED_NOW.minusSeconds(300));
        Student studentInDeactivatedAcademy =
                Student.register(
                        deactivatedAcademy.getId(),
                        membershipInDeactivatedAcademy.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(300));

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
                                        ACTOR_USER_ID,
                                        studentInDeactivatedAcademy.getId(),
                                        validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite criar fichas de treino.");

        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, FIXED_NOW.minusSeconds(300));
        Student activeStudent =
                Student.register(
                        academyId,
                        activeMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(300));
        when(studentRepository.findByIdAndAcademyId(activeStudent.getId(), academyId))
                .thenReturn(Optional.of(activeStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));

        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        activeStudent.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Treino\nQuebra", null, null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.create(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        activeStudent.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Treino AB",
                                                null,
                                                null,
                                                LocalDate.of(2026, 12, 20),
                                                LocalDate.of(2026, 12, 19))))
                .isInstanceOf(BusinessRuleException.class);
        verify(workoutPlanRepository, never()).saveAndFlush(any());
    }

    @Test
    void getsPlanByIdAndListsStudentHistoryPreservingOrderAndDeactivatedStudentHistory() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentOnlyScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        Student studentRecord =
                Student.register(
                        academyId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Aluno Histórico",
                        "hist@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(3600));
        UUID studentId = studentRecord.getId();
        UUID missingPlanId = UUID.randomUUID();

        assertThatThrownBy(() -> service.getById(studentOnlyScope, missingPlanId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getById(null, missingPlanId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.listByStudent(studentOnlyScope, studentId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.listByStudent(null, studentId))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(studentRepository, workoutPlanRepository);

        assertThatThrownBy(
                        () ->
                                new WorkoutPlanService(
                                        null,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutPlanService(
                                        workoutPlanRepository,
                                        null,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutPlanService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        null,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutPlanService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        null,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutPlanService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        null,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutPlanService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        null))
                .isInstanceOf(NullPointerException.class);

        SaveWorkoutPlanCommand validCommand =
                new SaveWorkoutPlanCommand("Ficha A", null, null, null, null);
        assertThatThrownBy(() -> service.create(professionalScope, null, studentId, validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> service.create(professionalScope, ACTOR_USER_ID, null, validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> service.create(professionalScope, ACTOR_USER_ID, studentId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getById(professionalScope, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.listByStudent(professionalScope, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WorkoutPlanResponse.from(null))
                .isInstanceOf(NullPointerException.class);

        when(workoutPlanRepository.findByIdAndAcademyId(missingPlanId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById(professionalScope, missingPlanId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");

        UUID missingStudentId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingStudentId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.listByStudent(professionalScope, missingStudentId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");
        verify(workoutPlanRepository, never())
                .findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(any(), any());

        WorkoutPlan newerPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        ACTOR_USER_ID,
                        null,
                        "Ficha B",
                        "Força",
                        null,
                        LocalDate.of(2026, 12, 20),
                        LocalDate.of(2027, 1, 20),
                        FIXED_NOW);
        WorkoutPlan olderPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        ACTOR_USER_ID,
                        null,
                        "Ficha A",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(60));

        when(workoutPlanRepository.findByIdAndAcademyId(newerPlan.getId(), academyId))
                .thenReturn(Optional.of(newerPlan));
        WorkoutPlanResponse found = service.getById(professionalScope, newerPlan.getId());
        assertThat(found.id()).isEqualTo(newerPlan.getId());
        assertThat(found.title()).isEqualTo("Ficha B");
        assertThat(found.goal()).isEqualTo("Força");

        when(studentRepository.findByIdAndAcademyId(studentId, academyId))
                .thenReturn(Optional.of(studentRecord));
        when(workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                        studentId, academyId))
                .thenReturn(List.of());
        assertThat(service.listByStudent(professionalScope, studentId)).isEmpty();

        when(workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                        studentId, academyId))
                .thenReturn(List.of(newerPlan, olderPlan));

        List<WorkoutPlanResponse> listed = service.listByStudent(professionalScope, studentId);
        assertThat(listed).extracting(WorkoutPlanResponse::id).containsExactly(newerPlan.getId(), olderPlan.getId());
    }

    @Test
    void updatesDraftAndReleasedPlansWithinProfessionalScopeIncludingClearingOptionalFields() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Instant releasedAt = FIXED_NOW.minusSeconds(300);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User pendingUser =
                User.createPendingActivation(
                        "Aluno Pendente",
                        "pendente.update@fitmanager.com",
                        false,
                        initialCreatedAt);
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

        WorkoutPlan draftPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia AB",
                        "Ganho de massa",
                        "Observação inicial",
                        LocalDate.of(2026, 12, 10),
                        LocalDate.of(2027, 1, 10),
                        initialCreatedAt);

        when(workoutPlanRepository.findByIdAndAcademyId(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(draftPlan));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutPlanRepository.saveAndFlush(any(WorkoutPlan.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LocalDate newStart = LocalDate.of(2026, 12, 20);
        LocalDate newEnd = LocalDate.of(2027, 2, 20);
        WorkoutPlanResponse updatedDraft =
                service.update(
                        professionalScope,
                        draftPlan.getId(),
                        new SaveWorkoutPlanCommand(
                                "  Hipertrofia ABC  ",
                                "  Força e resistência  ",
                                "  Linha 1\n  Linha 2  ",
                                newStart,
                                newEnd));

        assertThat(updatedDraft.id()).isEqualTo(draftPlan.getId());
        assertThat(updatedDraft.studentId()).isEqualTo(student.getId());
        assertThat(updatedDraft.createdByUserId()).isEqualTo(ACTOR_USER_ID);
        assertThat(updatedDraft.sourcePlanId()).isNull();
        assertThat(updatedDraft.status()).isEqualTo(WorkoutPlanStatus.DRAFT);
        assertThat(updatedDraft.title()).isEqualTo("Hipertrofia ABC");
        assertThat(updatedDraft.goal()).isEqualTo("Força e resistência");
        assertThat(updatedDraft.notes()).isEqualTo("Linha 1\n  Linha 2");
        assertThat(updatedDraft.startsOn()).isEqualTo(newStart);
        assertThat(updatedDraft.endsOn()).isEqualTo(newEnd);
        assertThat(updatedDraft.releasedAt()).isNull();
        assertThat(updatedDraft.archivedAt()).isNull();
        assertThat(updatedDraft.createdAt()).isEqualTo(initialCreatedAt);
        assertThat(updatedDraft.updatedAt()).isEqualTo(FIXED_NOW);

        // Limpa campos opcionais (goal, notes, startsOn, endsOn -> null)
        WorkoutPlanResponse clearedOptional =
                service.update(
                        professionalScope,
                        draftPlan.getId(),
                        new SaveWorkoutPlanCommand("Ficha Limpa", "   ", null, null, null));

        assertThat(clearedOptional.title()).isEqualTo("Ficha Limpa");
        assertThat(clearedOptional.goal()).isNull();
        assertThat(clearedOptional.notes()).isNull();
        assertThat(clearedOptional.startsOn()).isNull();
        assertThat(clearedOptional.endsOn()).isNull();

        // Ficha RELEASED também pode editar metadados preservando status e releasedAt
        WorkoutPlan releasedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Treino Liberado",
                        "Objetivo inicial",
                        "Obs inicial",
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31),
                        initialCreatedAt);
        releasedPlan.release(releasedAt);
        when(workoutPlanRepository.findByIdAndAcademyId(releasedPlan.getId(), academyId))
                .thenReturn(Optional.of(releasedPlan));

        LocalDate singleDay = LocalDate.of(2026, 12, 24);
        WorkoutPlanResponse updatedReleased =
                service.update(
                        professionalScope,
                        releasedPlan.getId(),
                        new SaveWorkoutPlanCommand(
                                "Treino Liberado Ajustado",
                                "Condicionamento",
                                "Nova observação",
                                singleDay,
                                singleDay));

        assertThat(updatedReleased.status()).isEqualTo(WorkoutPlanStatus.RELEASED);
        assertThat(updatedReleased.releasedAt()).isEqualTo(releasedAt);
        assertThat(updatedReleased.archivedAt()).isNull();
        assertThat(updatedReleased.title()).isEqualTo("Treino Liberado Ajustado");
        assertThat(updatedReleased.goal()).isEqualTo("Condicionamento");
        assertThat(updatedReleased.notes()).isEqualTo("Nova observação");
        assertThat(updatedReleased.startsOn()).isEqualTo(singleDay);
        assertThat(updatedReleased.endsOn()).isEqualTo(singleDay);
        assertThat(updatedReleased.createdAt()).isEqualTo(initialCreatedAt);
        assertThat(updatedReleased.updatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void rejectsUpdateWhenScopeMissingPlanForeignArchivedStudentIneligibleOrInputInvalid() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentOnlyScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        UUID planId = UUID.randomUUID();
        SaveWorkoutPlanCommand validCommand =
                new SaveWorkoutPlanCommand("Ficha Atualizada", "Força", null, null, null);

        assertThatThrownBy(() -> service.update(studentOnlyScope, planId, validCommand))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.update(null, planId, validCommand))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.update(professionalScope, null, validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, planId, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(workoutPlanRepository, studentRepository, membershipRepository);

        when(workoutPlanRepository.findByIdAndAcademyId(planId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(professionalScope, planId, validCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
        verifyNoInteractions(studentRepository, membershipRepository);

        // Ficha ARCHIVED não pode ser alterada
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
        when(workoutPlanRepository.findByIdAndAcademyId(archivedPlan.getId(), academyId))
                .thenReturn(Optional.of(archivedPlan));
        assertThatThrownBy(
                        () -> service.update(professionalScope, archivedPlan.getId(), validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser alterada.");

        // Vínculo inativo do aluno bloqueia edição
        User inactiveMembershipUser =
                User.createActive(
                        "Aluno Inativo",
                        "inativo.update@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(
                        inactiveMembershipUser,
                        academy,
                        MembershipRole.STUDENT,
                        initialCreatedAt);
        inactiveMembership.deactivate(FIXED_NOW.minusSeconds(120));
        Student inactiveMembershipStudent =
                Student.register(
                        academyId,
                        inactiveMembership.getId(),
                        inactiveMembershipUser.getId(),
                        inactiveMembershipUser.getName(),
                        inactiveMembershipUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planOfInactiveMembership =
                WorkoutPlan.createDraft(
                        academyId,
                        inactiveMembershipStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Original",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyId(
                        planOfInactiveMembership.getId(), academyId))
                .thenReturn(Optional.of(planOfInactiveMembership));
        when(studentRepository.findByIdAndAcademyId(
                        inactiveMembershipStudent.getId(), academyId))
                .thenReturn(Optional.of(inactiveMembershipStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveMembership));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        planOfInactiveMembership.getId(),
                                        validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não permite alterar ficha de treino.");

        // Conta de usuário desativada bloqueia edição
        User deactivatedUser =
                User.createActive(
                        "Usuário Inativo",
                        "desativada.update@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        deactivatedUser.deactivate();
        UserAcademyMembership deactivatedUserMembership =
                UserAcademyMembership.grant(
                        deactivatedUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student deactivatedUserStudent =
                Student.register(
                        academyId,
                        deactivatedUserMembership.getId(),
                        deactivatedUser.getId(),
                        deactivatedUser.getName(),
                        deactivatedUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planOfDeactivatedUser =
                WorkoutPlan.createDraft(
                        academyId,
                        deactivatedUserStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Original",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyId(planOfDeactivatedUser.getId(), academyId))
                .thenReturn(Optional.of(planOfDeactivatedUser));
        when(studentRepository.findByIdAndAcademyId(deactivatedUserStudent.getId(), academyId))
                .thenReturn(Optional.of(deactivatedUserStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        deactivatedUserMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(deactivatedUserMembership));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        planOfDeactivatedUser.getId(),
                                        validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite alterar ficha de treino.");

        // Academia desativada bloqueia edição
        Academy deactivatedAcademy =
                Academy.create("Academia Desativada", null, null, null, initialCreatedAt);
        deactivatedAcademy.deactivate(FIXED_NOW.minusSeconds(50));
        AcademyScope deactivatedAcademyScope =
                new AcademyScope(deactivatedAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        User activeUser =
                User.createActive(
                        "Aluno Ativo",
                        "acad.inativa.update@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membershipInDeactivatedAcademy =
                UserAcademyMembership.grant(
                        activeUser,
                        deactivatedAcademy,
                        MembershipRole.STUDENT,
                        initialCreatedAt);
        Student studentInDeactivatedAcademy =
                Student.register(
                        deactivatedAcademy.getId(),
                        membershipInDeactivatedAcademy.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planInDeactivatedAcademy =
                WorkoutPlan.createDraft(
                        deactivatedAcademy.getId(),
                        studentInDeactivatedAcademy.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Academia Inativa",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyId(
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
                                service.update(
                                        deactivatedAcademyScope,
                                        planInDeactivatedAcademy.getId(),
                                        validCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite alterar fichas de treino.");

        // Datas invertidas / textos inválidos rejeitados (422) sem persistir nem mutar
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
        WorkoutPlan editablePlan =
                WorkoutPlan.createDraft(
                        academyId,
                        activeStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Título Preservado",
                        "Meta Preservada",
                        "Obs Preservada",
                        LocalDate.of(2026, 12, 10),
                        LocalDate.of(2027, 1, 10),
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyId(editablePlan.getId(), academyId))
                .thenReturn(Optional.of(editablePlan));
        when(studentRepository.findByIdAndAcademyId(activeStudent.getId(), academyId))
                .thenReturn(Optional.of(activeStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));

        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        editablePlan.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Título\nQuebra", null, null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        editablePlan.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Título OK",
                                                "Meta\u0000Proibida",
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        editablePlan.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Título OK",
                                                null,
                                                "Obs\u0000Proibida",
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        editablePlan.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Título OK",
                                                null,
                                                null,
                                                LocalDate.of(2026, 12, 20),
                                                LocalDate.of(2026, 12, 19))))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(editablePlan.getTitle()).isEqualTo("Título Preservado");
        assertThat(editablePlan.getGoal()).isEqualTo("Meta Preservada");
        assertThat(editablePlan.getNotes()).isEqualTo("Obs Preservada");
        verify(workoutPlanRepository, never()).saveAndFlush(any());
    }

    @Test
    void releasesDraftPlansAtomicallyArchivingPreviousReleasedAndEnforcingPreconditions() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        LocalDate todayUtc = LocalDate.ofInstant(FIXED_NOW, ZoneOffset.UTC);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User pendingUser =
                User.createPendingActivation(
                        "Aluno Pendente Release",
                        "pendente.release@fitmanager.com",
                        false,
                        initialCreatedAt);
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

        WorkoutPlan firstDraft =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha 1",
                        null,
                        null,
                        todayUtc.plusDays(1),
                        todayUtc.plusDays(30),
                        initialCreatedAt);
        WorkoutDay firstDay =
                WorkoutDay.create(
                        academyId,
                        firstDraft.getId(),
                        "A",
                        "Treino A",
                        1,
                        null,
                        initialCreatedAt);
        PrescribedExercise firstExercise =
                PrescribedExercise.create(
                        academyId,
                        firstDay.getId(),
                        UUID.randomUUID(),
                        1,
                        3,
                        "10",
                        null,
                        null,
                        null,
                        initialCreatedAt);

        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(firstDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(firstDraft.getId(), academyId))
                .thenReturn(Optional.of(firstDraft));
        when(studentRepository.findByIdAndAcademyIdForUpdate(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(firstDraft.getId(), academyId))
                .thenReturn(List.of(firstDay));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(firstDay.getId()), academyId))
                .thenReturn(List.of(firstExercise));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.empty());
        when(workoutPlanRepository.saveAndFlush(any(WorkoutPlan.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1) Liberação inicial sem ficha prévia (aluno PENDING_ACTIVATION com vínculo ativo, startsOn futuro permitido)
        WorkoutPlanResponse firstReleased = service.release(professionalScope, firstDraft.getId());
        assertThat(firstReleased.status()).isEqualTo(WorkoutPlanStatus.RELEASED);
        assertThat(firstReleased.releasedAt()).isEqualTo(FIXED_NOW);
        assertThat(firstReleased.archivedAt()).isNull();
        assertThat(firstReleased.updatedAt()).isEqualTo(FIXED_NOW);

        // 2) Segunda ficha com endsOn == todayUtc substitui firstDraft atomicamente (archive antes de release)
        WorkoutPlan secondDraft =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        firstDraft.getId(),
                        "Ficha 2",
                        null,
                        null,
                        todayUtc.minusDays(7),
                        todayUtc,
                        initialCreatedAt.plusSeconds(120));
        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId, secondDraft.getId(), "A", "Peito", 1, null, initialCreatedAt);
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId, secondDraft.getId(), "B", "Costas", 2, null, initialCreatedAt);
        PrescribedExercise peA =
                PrescribedExercise.create(
                        academyId, dayA.getId(), UUID.randomUUID(), 1, 4, "8-12", null, 90, null, initialCreatedAt);
        PrescribedExercise peB =
                PrescribedExercise.create(
                        academyId, dayB.getId(), UUID.randomUUID(), 1, 3, "12", null, 60, null, initialCreatedAt);

        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(secondDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(secondDraft.getId(), academyId))
                .thenReturn(Optional.of(secondDraft));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(secondDraft.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(dayA.getId(), dayB.getId()), academyId))
                .thenReturn(List.of(peA, peB));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(firstDraft));

        WorkoutPlanResponse secondReleased = service.release(professionalScope, secondDraft.getId());
        assertThat(secondReleased.status()).isEqualTo(WorkoutPlanStatus.RELEASED);
        assertThat(secondReleased.releasedAt()).isEqualTo(FIXED_NOW);
        assertThat(firstDraft.getStatus()).isEqualTo(WorkoutPlanStatus.ARCHIVED);
        assertThat(firstDraft.getArchivedAt()).isEqualTo(FIXED_NOW);

        InOrder order = Mockito.inOrder(studentRepository, workoutPlanRepository);
        order.verify(workoutPlanRepository)
                .findStudentIdByIdAndAcademyId(secondDraft.getId(), academyId);
        order.verify(studentRepository).findByIdAndAcademyIdForUpdate(student.getId(), academyId);
        order.verify(workoutPlanRepository).findByIdAndAcademyIdForUpdate(secondDraft.getId(), academyId);
        order.verify(workoutPlanRepository).saveAndFlush(firstDraft);
        order.verify(workoutPlanRepository).saveAndFlush(secondDraft);

        // 3) Pré-condições 422 preservando secondDraft como RELEASED (nenhum saveAndFlush após falha)
        Mockito.clearInvocations(workoutPlanRepository);
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(secondDraft));

        assertThatThrownBy(() -> service.release(professionalScope, secondDraft.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino já está liberada.");
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(firstDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(firstDraft.getId(), academyId))
                .thenReturn(Optional.of(firstDraft));
        assertThatThrownBy(() -> service.release(professionalScope, firstDraft.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser liberada.");

        WorkoutPlan expiredDraft =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Expirada",
                        null,
                        null,
                        null,
                        todayUtc.minusDays(1),
                        initialCreatedAt);
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(expiredDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(expiredDraft.getId(), academyId))
                .thenReturn(Optional.of(expiredDraft));
        assertThatThrownBy(() -> service.release(professionalScope, expiredDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        WorkoutPlan noDaysDraft =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Sem Divisões",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(noDaysDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(noDaysDraft.getId(), academyId))
                .thenReturn(Optional.of(noDaysDraft));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(noDaysDraft.getId(), academyId))
                .thenReturn(List.of());
        assertThatThrownBy(() -> service.release(professionalScope, noDaysDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        WorkoutPlan emptyDayDraft =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Divisão Vazia",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        WorkoutDay populatedDay =
                WorkoutDay.create(
                        academyId, emptyDayDraft.getId(), "A", "Peito", 1, null, initialCreatedAt);
        WorkoutDay emptyDay =
                WorkoutDay.create(
                        academyId, emptyDayDraft.getId(), "B", "Costas Vazia", 2, null, initialCreatedAt);
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(emptyDayDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(emptyDayDraft.getId(), academyId))
                .thenReturn(Optional.of(emptyDayDraft));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        emptyDayDraft.getId(), academyId))
                .thenReturn(List.of(populatedDay, emptyDay));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(populatedDay.getId(), emptyDay.getId()), academyId))
                .thenReturn(
                        List.of(
                                PrescribedExercise.create(
                                        academyId,
                                        populatedDay.getId(),
                                        UUID.randomUUID(),
                                        1,
                                        3,
                                        "10",
                                        null,
                                        null,
                                        null,
                                        initialCreatedAt)));
        assertThatThrownBy(() -> service.release(professionalScope, emptyDayDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // Vínculo inativo, conta UserStatus.INACTIVE e academia desativada -> 422 sem arquivar vigente
        membership.deactivate(FIXED_NOW.minusSeconds(5));
        assertThatThrownBy(() -> service.release(professionalScope, emptyDayDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        User inactiveUser =
                User.createActive(
                        "Usuário Inativo Release",
                        "inativo.release@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership inactiveUserMembership =
                UserAcademyMembership.grant(
                        inactiveUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student studentWithInactiveUser =
                Student.register(
                        academyId,
                        inactiveUserMembership.getId(),
                        inactiveUser.getId(),
                        inactiveUser.getName(),
                        inactiveUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan inactiveUserDraft =
                WorkoutPlan.createDraft(
                        academyId,
                        studentWithInactiveUser.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Usuário Inativo",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        inactiveUserDraft.getId(), academyId))
                .thenReturn(Optional.of(studentWithInactiveUser.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(
                        studentWithInactiveUser.getId(), academyId))
                .thenReturn(Optional.of(studentWithInactiveUser));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveUserMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveUserMembership));
        assertThatThrownBy(() -> service.release(professionalScope, inactiveUserDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        Academy inactiveAcademy =
                Academy.create("Academia Desativada Release", null, null, null, initialCreatedAt);
        inactiveAcademy.deactivate(FIXED_NOW.minusSeconds(5));
        UserAcademyMembership inactiveAcademyMembership =
                UserAcademyMembership.grant(
                        pendingUser, inactiveAcademy, MembershipRole.STUDENT, initialCreatedAt);
        Student studentInInactiveAcademy =
                Student.register(
                        inactiveAcademy.getId(),
                        inactiveAcademyMembership.getId(),
                        pendingUser.getId(),
                        pendingUser.getName(),
                        pendingUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan inactiveAcademyDraft =
                WorkoutPlan.createDraft(
                        inactiveAcademy.getId(),
                        studentInInactiveAcademy.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Academia Inativa",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        AcademyScope inactiveAcademyScope =
                new AcademyScope(inactiveAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        inactiveAcademyDraft.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(
                        studentInInactiveAcademy.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveAcademyMembership.getId(),
                        inactiveAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveAcademyMembership));
        assertThatThrownBy(() -> service.release(inactiveAcademyScope, inactiveAcademyDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        verify(workoutPlanRepository, never()).saveAndFlush(any());
        assertThat(secondDraft.getStatus()).isEqualTo(WorkoutPlanStatus.RELEASED);

        assertThatThrownBy(() -> service.release(studentScope, emptyDayDraft.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.release(professionalScope, null))
                .isInstanceOf(NullPointerException.class);

        UUID unknownPlanId = UUID.randomUUID();
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(unknownPlanId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.release(professionalScope, unknownPlanId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
    }
}

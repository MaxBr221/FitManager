package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.notification.NotificationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.TestPasswordHashes;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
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
    private final NotificationService notificationService = mock(NotificationService.class);
    private final AdministrativeAuditService auditService =
            mock(AdministrativeAuditService.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final WorkoutPlanService service =
            new WorkoutPlanService(
                    workoutPlanRepository,
                    workoutDayRepository,
                    prescribedExerciseRepository,
                    studentRepository,
                    membershipRepository,
                    notificationService,
                    auditService,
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
                                        notificationService,
                                        auditService,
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
                                        notificationService,
                                        auditService,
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
                                        notificationService,
                                        auditService,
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
                                        notificationService,
                                        auditService,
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
                                        notificationService,
                                        auditService,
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
                                        null,
                                        auditService,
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
                                        notificationService,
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
                                        notificationService,
                                        auditService,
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
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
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
                        ACTOR_USER_ID,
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
                        ACTOR_USER_ID,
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
                        ACTOR_USER_ID,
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

        assertThatThrownBy(
                        () -> service.update(studentOnlyScope, ACTOR_USER_ID, planId, validCommand))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.update(null, ACTOR_USER_ID, planId, validCommand))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () -> service.update(professionalScope, ACTOR_USER_ID, null, validCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, ACTOR_USER_ID, planId, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(workoutPlanRepository, studentRepository, membershipRepository);

        when(workoutPlanRepository.findByIdAndAcademyId(planId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope, ACTOR_USER_ID, planId, validCommand))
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
                        () ->
                                service.update(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        archivedPlan.getId(),
                                        validCommand))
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
                                        ACTOR_USER_ID,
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
                                        ACTOR_USER_ID,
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
                                        ACTOR_USER_ID,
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
                                        ACTOR_USER_ID,
                                        editablePlan.getId(),
                                        new SaveWorkoutPlanCommand(
                                                "Título\nQuebra", null, null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        ACTOR_USER_ID,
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
                                        ACTOR_USER_ID,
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
                                        ACTOR_USER_ID,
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
        WorkoutPlanResponse firstReleased =
                service.release(professionalScope, ACTOR_USER_ID, firstDraft.getId());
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

        WorkoutPlanResponse secondReleased =
                service.release(professionalScope, ACTOR_USER_ID, secondDraft.getId());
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

        assertThatThrownBy(
                        () -> service.release(professionalScope, ACTOR_USER_ID, secondDraft.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino já está liberada.");
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(firstDraft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(firstDraft.getId(), academyId))
                .thenReturn(Optional.of(firstDraft));
        assertThatThrownBy(
                        () -> service.release(professionalScope, ACTOR_USER_ID, firstDraft.getId()))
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
        assertThatThrownBy(
                        () -> service.release(professionalScope, ACTOR_USER_ID, expiredDraft.getId()))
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
        assertThatThrownBy(
                        () -> service.release(professionalScope, ACTOR_USER_ID, noDaysDraft.getId()))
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
        assertThatThrownBy(
                        () ->
                                service.release(
                                        professionalScope, ACTOR_USER_ID, emptyDayDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // Vínculo inativo, conta UserStatus.INACTIVE e academia desativada -> 422 sem arquivar vigente
        membership.deactivate(FIXED_NOW.minusSeconds(5));
        assertThatThrownBy(
                        () ->
                                service.release(
                                        professionalScope, ACTOR_USER_ID, emptyDayDraft.getId()))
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
        assertThatThrownBy(
                        () ->
                                service.release(
                                        professionalScope, ACTOR_USER_ID, inactiveUserDraft.getId()))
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
        assertThatThrownBy(
                        () ->
                                service.release(
                                        inactiveAcademyScope,
                                        ACTOR_USER_ID,
                                        inactiveAcademyDraft.getId()))
                .isInstanceOf(BusinessRuleException.class);

        verify(workoutPlanRepository, never()).saveAndFlush(any());
        assertThat(secondDraft.getStatus()).isEqualTo(WorkoutPlanStatus.RELEASED);

        assertThatThrownBy(
                        () -> service.release(studentScope, ACTOR_USER_ID, emptyDayDraft.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.release(professionalScope, ACTOR_USER_ID, null))
                .isInstanceOf(NullPointerException.class);

        UUID unknownPlanId = UUID.randomUUID();
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(unknownPlanId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () -> service.release(professionalScope, ACTOR_USER_ID, unknownPlanId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
    }

    @Test
    void archivesDraftAndReleasedPlansIdempotentlyIncludingInactiveStudentAndRejectsInactiveAcademyAndUnauthorized() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(900);
        Instant releasedAt = FIXED_NOW.minusSeconds(300);
        Instant previousArchivedAt = FIXED_NOW.minusSeconds(120);
        Academy academy = Academy.create("Academia Alpha Archive", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User activeUser =
                User.createActive(
                        "Aluno Archive",
                        "aluno.archive@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student student =
                Student.register(
                        academyId,
                        activeMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);

        WorkoutPlan draft =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Rascunho Arquivável",
                        "Base",
                        null,
                        null,
                        null,
                        initialCreatedAt);
        WorkoutPlan released =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Liberada Arquivável",
                        "Hipertrofia",
                        null,
                        null,
                        null,
                        initialCreatedAt);
        released.release(releasedAt);
        WorkoutPlan alreadyArchived =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Histórico Anterior",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        alreadyArchived.archive(previousArchivedAt);

        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(draft.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(released.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(alreadyArchived.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(draft.getId(), academyId))
                .thenReturn(Optional.of(draft));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(released.getId(), academyId))
                .thenReturn(Optional.of(released));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        alreadyArchived.getId(), academyId))
                .thenReturn(Optional.of(alreadyArchived));
        when(workoutPlanRepository.saveAndFlush(any(WorkoutPlan.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        WorkoutPlanResponse archivedDraft =
                service.archive(professionalScope, ACTOR_USER_ID, draft.getId());
        assertThat(archivedDraft.status()).isEqualTo(WorkoutPlanStatus.ARCHIVED);
        assertThat(archivedDraft.releasedAt()).isNull();
        assertThat(archivedDraft.archivedAt()).isEqualTo(FIXED_NOW);
        assertThat(archivedDraft.updatedAt()).isEqualTo(FIXED_NOW);

        InOrder archiveOrder =
                Mockito.inOrder(workoutPlanRepository, studentRepository, membershipRepository);
        archiveOrder
                .verify(workoutPlanRepository)
                .findStudentIdByIdAndAcademyId(draft.getId(), academyId);
        archiveOrder
                .verify(studentRepository)
                .findByIdAndAcademyIdForUpdate(student.getId(), academyId);
        archiveOrder
                .verify(membershipRepository)
                .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT);
        archiveOrder
                .verify(workoutPlanRepository)
                .findByIdAndAcademyIdForUpdate(draft.getId(), academyId);
        archiveOrder.verify(workoutPlanRepository).saveAndFlush(draft);

        WorkoutPlanResponse archivedReleased =
                service.archive(professionalScope, ACTOR_USER_ID, released.getId());
        assertThat(archivedReleased.status()).isEqualTo(WorkoutPlanStatus.ARCHIVED);
        assertThat(archivedReleased.releasedAt()).isEqualTo(releasedAt);
        assertThat(archivedReleased.archivedAt()).isEqualTo(FIXED_NOW);

        WorkoutPlanResponse idempotentResponse =
                service.archive(professionalScope, ACTOR_USER_ID, alreadyArchived.getId());
        assertThat(idempotentResponse.status()).isEqualTo(WorkoutPlanStatus.ARCHIVED);
        assertThat(idempotentResponse.archivedAt()).isEqualTo(previousArchivedAt);
        assertThat(idempotentResponse.updatedAt()).isEqualTo(previousArchivedAt);
        verify(workoutPlanRepository, never()).saveAndFlush(alreadyArchived);

        // Vínculo e usuário desativados continuam permitindo arquivamento pela academia ativa
        activeMembership.deactivate(FIXED_NOW.minusSeconds(30));
        activeUser.deactivate();
        WorkoutPlan releasedForInactiveStudent =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Aluno Desativado",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        releasedForInactiveStudent.release(releasedAt);
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        releasedForInactiveStudent.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        releasedForInactiveStudent.getId(), academyId))
                .thenReturn(Optional.of(releasedForInactiveStudent));

        WorkoutPlanResponse archivedInactiveStudentPlan =
                service.archive(
                        professionalScope, ACTOR_USER_ID, releasedForInactiveStudent.getId());
        assertThat(archivedInactiveStudentPlan.status()).isEqualTo(WorkoutPlanStatus.ARCHIVED);
        assertThat(archivedInactiveStudentPlan.archivedAt()).isEqualTo(FIXED_NOW);

        // Academia desativada continua bloqueada com 422
        Academy inactiveAcademy =
                Academy.create("Academia Desativada Archive", null, null, null, initialCreatedAt);
        inactiveAcademy.deactivate(FIXED_NOW.minusSeconds(10));
        UserAcademyMembership inactiveAcademyMembership =
                UserAcademyMembership.grant(
                        activeUser, inactiveAcademy, MembershipRole.STUDENT, initialCreatedAt);
        Student studentInInactiveAcademy =
                Student.register(
                        inactiveAcademy.getId(),
                        inactiveAcademyMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan inactiveAcademyPlan =
                WorkoutPlan.createDraft(
                        inactiveAcademy.getId(),
                        studentInInactiveAcademy.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Academia Inativa Archive",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        AcademyScope inactiveAcademyScope =
                new AcademyScope(inactiveAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        inactiveAcademyPlan.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(
                        studentInInactiveAcademy.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveAcademyMembership.getId(),
                        inactiveAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveAcademyMembership));
        assertThatThrownBy(
                        () ->
                                service.archive(
                                        inactiveAcademyScope,
                                        ACTOR_USER_ID,
                                        inactiveAcademyPlan.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite arquivar fichas de treino.");
        verify(workoutPlanRepository, never()).saveAndFlush(inactiveAcademyPlan);

        assertThatThrownBy(() -> service.archive(studentScope, ACTOR_USER_ID, draft.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.archive(null, ACTOR_USER_ID, draft.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.archive(professionalScope, ACTOR_USER_ID, null))
                .isInstanceOf(NullPointerException.class);

        UUID unknownPlanId = UUID.randomUUID();
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(unknownPlanId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.archive(professionalScope, ACTOR_USER_ID, unknownPlanId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
    }

    @Test
    void listsStudentWorkoutPlansFilteringByOptionalStatusAndOrderingArchivedHistory() {
        Academy academy = Academy.create("Academia History", null, null, null, FIXED_NOW.minusSeconds(600));
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        Student student =
                Student.register(
                        academyId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Aluno Histórico",
                        "hist@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(500));
        UUID studentId = student.getId();

        WorkoutPlan draft =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        ACTOR_USER_ID,
                        null,
                        "Rascunho",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        WorkoutPlan released =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        ACTOR_USER_ID,
                        null,
                        "Vigente",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(100));
        released.release(FIXED_NOW.minusSeconds(80));
        WorkoutPlan archivedRecent =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        ACTOR_USER_ID,
                        null,
                        "Arquivada Recente",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(300));
        archivedRecent.archive(FIXED_NOW.minusSeconds(10));
        WorkoutPlan archivedOlder =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        ACTOR_USER_ID,
                        null,
                        "Arquivada Antiga",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(200));
        archivedOlder.archive(FIXED_NOW.minusSeconds(50));

        when(studentRepository.findByIdAndAcademyId(studentId, academyId))
                .thenReturn(Optional.of(student));
        when(workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                        studentId, academyId))
                .thenReturn(List.of(draft, released, archivedOlder, archivedRecent));
        when(workoutPlanRepository
                        .findAllByStudentIdAndAcademyIdAndStatusOrderByArchivedAtDescIdDesc(
                                studentId, academyId, WorkoutPlanStatus.ARCHIVED))
                .thenReturn(List.of(archivedRecent, archivedOlder));
        when(workoutPlanRepository
                        .findAllByStudentIdAndAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
                                studentId, academyId, WorkoutPlanStatus.DRAFT))
                .thenReturn(List.of(draft));
        when(workoutPlanRepository
                        .findAllByStudentIdAndAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
                                studentId, academyId, WorkoutPlanStatus.RELEASED))
                .thenReturn(List.of(released));

        assertThat(service.listByStudent(professionalScope, studentId, null))
                .extracting(WorkoutPlanResponse::id)
                .containsExactly(
                        draft.getId(),
                        released.getId(),
                        archivedOlder.getId(),
                        archivedRecent.getId());
        assertThat(
                        service.listByStudent(
                                professionalScope, studentId, WorkoutPlanStatus.ARCHIVED))
                .extracting(WorkoutPlanResponse::id)
                .containsExactly(archivedRecent.getId(), archivedOlder.getId());
        assertThat(service.listByStudent(professionalScope, studentId, WorkoutPlanStatus.DRAFT))
                .extracting(WorkoutPlanResponse::id)
                .containsExactly(draft.getId());
        assertThat(
                        service.listByStudent(
                                professionalScope, studentId, WorkoutPlanStatus.RELEASED))
                .extracting(WorkoutPlanResponse::id)
                .containsExactly(released.getId());
        verifyNoInteractions(membershipRepository);

        assertThatThrownBy(() -> service.listByStudent(studentScope, studentId, WorkoutPlanStatus.ARCHIVED))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.listByStudent(professionalScope, null, WorkoutPlanStatus.ARCHIVED))
                .isInstanceOf(NullPointerException.class);

        UUID missingStudentId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingStudentId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.listByStudent(
                                        professionalScope,
                                        missingStudentId,
                                        WorkoutPlanStatus.ARCHIVED))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicatesArchivedAndReleasedPlansToSameOrDifferentStudentInBatchPreservingInactiveExercises() {
        Instant createdAt = FIXED_NOW.minusSeconds(1200);
        Academy academy = Academy.create("Academia Duplicação", null, null, null, createdAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User sourceUser =
                User.createActive(
                        "Aluno Origem",
                        "origem.dup@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership sourceMembership =
                UserAcademyMembership.grant(sourceUser, academy, MembershipRole.STUDENT, createdAt);
        sourceMembership.deactivate(FIXED_NOW.minusSeconds(300));
        Student sourceStudent =
                Student.register(
                        academyId,
                        sourceMembership.getId(),
                        sourceUser.getId(),
                        sourceUser.getName(),
                        sourceUser.getEmail(),
                        null,
                        createdAt);

        User targetUser =
                User.createActive(
                        "Aluno Destino",
                        "destino.dup@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership targetActiveMembership =
                UserAcademyMembership.grant(targetUser, academy, MembershipRole.STUDENT, createdAt);
        Student activeOriginOrTarget =
                Student.register(
                        academyId,
                        targetActiveMembership.getId(),
                        targetUser.getId(),
                        targetUser.getName(),
                        targetUser.getEmail(),
                        null,
                        createdAt);

        User pendingUser =
                User.createPendingActivation(
                        "Aluno Pendente Destino",
                        "pendente.dup@fitmanager.com",
                        false,
                        createdAt);
        UserAcademyMembership pendingTargetMembership =
                UserAcademyMembership.grant(
                        pendingUser, academy, MembershipRole.STUDENT, createdAt);
        Student pendingTargetStudent =
                Student.register(
                        academyId,
                        pendingTargetMembership.getId(),
                        pendingUser.getId(),
                        pendingUser.getName(),
                        pendingUser.getEmail(),
                        null,
                        createdAt);

        WorkoutPlan archivedSource =
                WorkoutPlan.createDraft(
                        academyId,
                        activeOriginOrTarget.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia Base",
                        "Ganho de massa",
                        "Controle excêntrico",
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2026, 3, 1),
                        createdAt);
        archivedSource.release(createdAt.plusSeconds(60));
        archivedSource.archive(createdAt.plusSeconds(600));

        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId, archivedSource.getId(), "A", "Peito e Tríceps", 1, "Foco A", createdAt);
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId, archivedSource.getId(), "B", "Costas e Bíceps", 2, null, createdAt);
        UUID inactiveCatalogExerciseId = UUID.randomUUID();
        UUID activeCatalogExerciseId = UUID.randomUUID();
        PrescribedExercise exA1 =
                PrescribedExercise.create(
                        academyId,
                        dayA.getId(),
                        inactiveCatalogExerciseId,
                        1,
                        4,
                        "8-10",
                        new BigDecimal("42.50"),
                        90,
                        "Cadência 3-1-1",
                        createdAt);
        PrescribedExercise exA2 =
                PrescribedExercise.create(
                        academyId,
                        dayA.getId(),
                        activeCatalogExerciseId,
                        2,
                        3,
                        "12",
                        new BigDecimal("20.00"),
                        60,
                        null,
                        createdAt);
        PrescribedExercise exB1 =
                PrescribedExercise.create(
                        academyId,
                        dayB.getId(),
                        activeCatalogExerciseId,
                        1,
                        3,
                        "Falha",
                        null,
                        60,
                        null,
                        createdAt);

        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(archivedSource.getId(), academyId))
                .thenReturn(Optional.of(activeOriginOrTarget.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(activeOriginOrTarget.getId(), academyId))
                .thenReturn(Optional.of(activeOriginOrTarget));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        targetActiveMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(targetActiveMembership));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(archivedSource.getId(), academyId))
                .thenReturn(Optional.of(archivedSource));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        archivedSource.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(dayA.getId(), dayB.getId()), academyId))
                .thenReturn(List.of(exA1, exA2, exB1));
        when(workoutPlanRepository.saveAndFlush(any(WorkoutPlan.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(workoutDayRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(prescribedExerciseRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        WorkoutPlanResponse sameStudentCopy =
                service.duplicate(
                        professionalScope,
                        ACTOR_USER_ID,
                        archivedSource.getId(),
                        DuplicateWorkoutPlanCommand.empty());

        assertThat(sameStudentCopy.id()).isNotEqualTo(archivedSource.getId());
        assertThat(sameStudentCopy.studentId()).isEqualTo(activeOriginOrTarget.getId());
        assertThat(sameStudentCopy.createdByUserId()).isEqualTo(ACTOR_USER_ID);
        assertThat(sameStudentCopy.sourcePlanId()).isEqualTo(archivedSource.getId());
        assertThat(sameStudentCopy.title()).isEqualTo("Hipertrofia Base");
        assertThat(sameStudentCopy.goal()).isEqualTo("Ganho de massa");
        assertThat(sameStudentCopy.notes()).isEqualTo("Controle excêntrico");
        assertThat(sameStudentCopy.status()).isEqualTo(WorkoutPlanStatus.DRAFT);
        assertThat(sameStudentCopy.startsOn()).isNull();
        assertThat(sameStudentCopy.endsOn()).isNull();
        assertThat(sameStudentCopy.releasedAt()).isNull();
        assertThat(sameStudentCopy.archivedAt()).isNull();
        assertThat(sameStudentCopy.createdAt()).isEqualTo(FIXED_NOW);

        ArgumentCaptor<List<WorkoutDay>> daysCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<PrescribedExercise>> exercisesCaptor =
                ArgumentCaptor.forClass(List.class);
        InOrder order =
                Mockito.inOrder(
                        workoutPlanRepository,
                        studentRepository,
                        membershipRepository,
                        workoutDayRepository,
                        prescribedExerciseRepository);
        order.verify(workoutPlanRepository)
                .findStudentIdByIdAndAcademyId(archivedSource.getId(), academyId);
        order.verify(studentRepository)
                .findByIdAndAcademyIdForUpdate(activeOriginOrTarget.getId(), academyId);
        order.verify(membershipRepository)
                .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        targetActiveMembership.getId(), academyId, MembershipRole.STUDENT);
        order.verify(workoutPlanRepository)
                .findByIdAndAcademyIdForUpdate(archivedSource.getId(), academyId);
        order.verify(workoutPlanRepository).saveAndFlush(any(WorkoutPlan.class));
        order.verify(workoutDayRepository).saveAllAndFlush(daysCaptor.capture());
        order.verify(prescribedExerciseRepository).saveAllAndFlush(exercisesCaptor.capture());

        List<WorkoutDay> copiedDays = daysCaptor.getValue();
        assertThat(copiedDays).hasSize(2);
        assertThat(copiedDays.get(0).getId()).isNotEqualTo(dayA.getId());
        assertThat(copiedDays.get(0).getWorkoutPlanId()).isEqualTo(sameStudentCopy.id());
        assertThat(copiedDays.get(0).getDivisionCode()).isEqualTo("A");
        assertThat(copiedDays.get(0).getTitle()).isEqualTo("Peito e Tríceps");
        assertThat(copiedDays.get(0).getPosition()).isEqualTo(1);
        assertThat(copiedDays.get(0).getNotes()).isEqualTo("Foco A");
        assertThat(copiedDays.get(1).getPosition()).isEqualTo(2);

        List<PrescribedExercise> copiedExercises = exercisesCaptor.getValue();
        assertThat(copiedExercises).hasSize(3);
        assertThat(copiedExercises.get(0).getId()).isNotEqualTo(exA1.getId());
        assertThat(copiedExercises.get(0).getWorkoutDayId()).isEqualTo(copiedDays.get(0).getId());
        assertThat(copiedExercises.get(0).getExerciseId()).isEqualTo(inactiveCatalogExerciseId);
        assertThat(copiedExercises.get(0).getPosition()).isEqualTo(1);
        assertThat(copiedExercises.get(0).getSets()).isEqualTo(4);
        assertThat(copiedExercises.get(0).getReps()).isEqualTo("8-10");
        assertThat(copiedExercises.get(0).getSuggestedLoadKg())
                .isEqualByComparingTo(new BigDecimal("42.50"));
        assertThat(copiedExercises.get(0).getRestSeconds()).isEqualTo(90);
        assertThat(copiedExercises.get(0).getNotes()).isEqualTo("Cadência 3-1-1");
        assertThat(copiedExercises.get(1).getWorkoutDayId()).isEqualTo(copiedDays.get(0).getId());
        assertThat(copiedExercises.get(1).getPosition()).isEqualTo(2);
        assertThat(copiedExercises.get(1).getSuggestedLoadKg())
                .isEqualByComparingTo(new BigDecimal("20.00"));
        assertThat(copiedExercises.get(2).getWorkoutDayId()).isEqualTo(copiedDays.get(1).getId());
        assertThat(copiedExercises.get(2).getExerciseId()).isEqualTo(activeCatalogExerciseId);
        assertThat(copiedExercises.get(2).getPosition()).isEqualTo(1);
        assertThat(copiedExercises.get(2).getSuggestedLoadKg()).isNull();

        // Duplicação entre alunos diferentes: origem desativada (RELEASED) -> destino PENDING_ACTIVATION com overrides
        WorkoutPlan releasedSourceFromInactiveStudent =
                WorkoutPlan.createDraft(
                        academyId,
                        sourceStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Modelo Original",
                        "Resistência",
                        "Nota original",
                        null,
                        null,
                        createdAt);
        releasedSourceFromInactiveStudent.release(createdAt.plusSeconds(30));

        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        releasedSourceFromInactiveStudent.getId(), academyId))
                .thenReturn(Optional.of(sourceStudent.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(
                        pendingTargetStudent.getId(), academyId))
                .thenReturn(Optional.of(pendingTargetStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        pendingTargetMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(pendingTargetMembership));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        releasedSourceFromInactiveStudent.getId(), academyId))
                .thenReturn(Optional.of(releasedSourceFromInactiveStudent));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        releasedSourceFromInactiveStudent.getId(), academyId))
                .thenReturn(List.of());

        UUID otherActorUserId = UUID.randomUUID();
        LocalDate newStart = LocalDate.of(2027, 2, 1);
        LocalDate newEnd = LocalDate.of(2027, 4, 1);
        WorkoutPlanResponse crossStudentCopy =
                service.duplicate(
                        professionalScope,
                        otherActorUserId,
                        releasedSourceFromInactiveStudent.getId(),
                        new DuplicateWorkoutPlanCommand(
                                pendingTargetStudent.getId(),
                                "Modelo Adaptado",
                                "Força Pura",
                                "Ajustado para aluno B",
                                newStart,
                                newEnd));

        assertThat(crossStudentCopy.studentId()).isEqualTo(pendingTargetStudent.getId());
        assertThat(crossStudentCopy.createdByUserId()).isEqualTo(otherActorUserId);
        assertThat(crossStudentCopy.sourcePlanId())
                .isEqualTo(releasedSourceFromInactiveStudent.getId());
        assertThat(crossStudentCopy.title()).isEqualTo("Modelo Adaptado");
        assertThat(crossStudentCopy.goal()).isEqualTo("Força Pura");
        assertThat(crossStudentCopy.notes()).isEqualTo("Ajustado para aluno B");
        assertThat(crossStudentCopy.startsOn()).isEqualTo(newStart);
        assertThat(crossStudentCopy.endsOn()).isEqualTo(newEnd);
        assertThat(crossStudentCopy.status()).isEqualTo(WorkoutPlanStatus.DRAFT);

        // Duplicação de DRAFT com divisão sem exercícios prescritos
        WorkoutPlan draftWithEmptyDay =
                WorkoutPlan.createDraft(
                        academyId,
                        pendingTargetStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Rascunho Sem Exercícios",
                        null,
                        null,
                        null,
                        null,
                        createdAt);
        WorkoutDay emptyDay =
                WorkoutDay.create(
                        academyId, draftWithEmptyDay.getId(), "A", "Divisão Vazia", 1, null, createdAt);
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        draftWithEmptyDay.getId(), academyId))
                .thenReturn(Optional.of(pendingTargetStudent.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        draftWithEmptyDay.getId(), academyId))
                .thenReturn(Optional.of(draftWithEmptyDay));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        draftWithEmptyDay.getId(), academyId))
                .thenReturn(List.of(emptyDay));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(emptyDay.getId()), academyId))
                .thenReturn(List.of());

        WorkoutPlanResponse emptyDayCopy =
                service.duplicate(
                        professionalScope,
                        ACTOR_USER_ID,
                        draftWithEmptyDay.getId(),
                        DuplicateWorkoutPlanCommand.empty());
        assertThat(emptyDayCopy.status()).isEqualTo(WorkoutPlanStatus.DRAFT);
        assertThat(emptyDayCopy.sourcePlanId()).isEqualTo(draftWithEmptyDay.getId());
        verify(prescribedExerciseRepository, Mockito.times(1)).saveAllAndFlush(anyList());
    }

    @Test
    void rejectsDuplicateWhenTargetStudentOrAcademyIneligibleInvalidDatesOrUnauthorized() {
        Instant createdAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Dup Guards", null, null, null, createdAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User inactiveMemberUser =
                User.createActive(
                        "Aluno Inativo Dup",
                        "inativo.dup@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(
                        inactiveMemberUser, academy, MembershipRole.STUDENT, createdAt);
        inactiveMembership.deactivate(FIXED_NOW.minusSeconds(30));
        Student inactiveStudent =
                Student.register(
                        academyId,
                        inactiveMembership.getId(),
                        inactiveMemberUser.getId(),
                        inactiveMemberUser.getName(),
                        inactiveMemberUser.getEmail(),
                        null,
                        createdAt);

        User inactiveUser =
                User.createActive(
                        "User Inativo Dup",
                        "user.inativo.dup@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership activeMembershipInactiveUser =
                UserAcademyMembership.grant(
                        inactiveUser, academy, MembershipRole.STUDENT, createdAt);
        Student studentWithInactiveUser =
                Student.register(
                        academyId,
                        activeMembershipInactiveUser.getId(),
                        inactiveUser.getId(),
                        inactiveUser.getName(),
                        inactiveUser.getEmail(),
                        null,
                        createdAt);

        WorkoutPlan sourcePlan =
                WorkoutPlan.createDraft(
                        academyId,
                        inactiveStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Fonte",
                        null,
                        null,
                        null,
                        null,
                        createdAt);

        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(sourcePlan.getId(), academyId))
                .thenReturn(Optional.of(inactiveStudent.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(inactiveStudent.getId(), academyId))
                .thenReturn(Optional.of(inactiveStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveMembership));

        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não permite duplicar ficha de treino.");

        when(studentRepository.findByIdAndAcademyIdForUpdate(
                        studentWithInactiveUser.getId(), academyId))
                .thenReturn(Optional.of(studentWithInactiveUser));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembershipInactiveUser.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembershipInactiveUser));
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        new DuplicateWorkoutPlanCommand(
                                                studentWithInactiveUser.getId(),
                                                null,
                                                null,
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite duplicar ficha de treino.");

        Academy inactiveAcademy =
                Academy.create("Academia Inativa Dup", null, null, null, createdAt);
        inactiveAcademy.deactivate(FIXED_NOW.minusSeconds(10));
        User activeUser =
                User.createActive(
                        "Ativo Acad Inativa",
                        "ativo.acad.dup@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership inactiveAcademyMembership =
                UserAcademyMembership.grant(
                        activeUser, inactiveAcademy, MembershipRole.STUDENT, createdAt);
        Student studentInInactiveAcademy =
                Student.register(
                        inactiveAcademy.getId(),
                        inactiveAcademyMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        createdAt);
        WorkoutPlan inactiveAcademyPlan =
                WorkoutPlan.createDraft(
                        inactiveAcademy.getId(),
                        studentInInactiveAcademy.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Fonte Acad Inativa",
                        null,
                        null,
                        null,
                        null,
                        createdAt);
        AcademyScope inactiveAcademyScope =
                new AcademyScope(inactiveAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(
                        inactiveAcademyPlan.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy.getId()));
        when(studentRepository.findByIdAndAcademyIdForUpdate(
                        studentInInactiveAcademy.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveAcademyMembership.getId(),
                        inactiveAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveAcademyMembership));
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        inactiveAcademyScope,
                                        ACTOR_USER_ID,
                                        inactiveAcademyPlan.getId(),
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite duplicar fichas de treino.");

        // Datas invertidas / controle proibido bloqueados antes de persistir
        User validUser =
                User.createActive(
                        "Aluno Válido Dup",
                        "valido.dup@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership validMembership =
                UserAcademyMembership.grant(validUser, academy, MembershipRole.STUDENT, createdAt);
        Student validStudent =
                Student.register(
                        academyId,
                        validMembership.getId(),
                        validUser.getId(),
                        validUser.getName(),
                        validUser.getEmail(),
                        null,
                        createdAt);
        when(studentRepository.findByIdAndAcademyIdForUpdate(validStudent.getId(), academyId))
                .thenReturn(Optional.of(validStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        validMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(validMembership));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(sourcePlan.getId(), academyId))
                .thenReturn(Optional.of(sourcePlan));

        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        new DuplicateWorkoutPlanCommand(
                                                validStudent.getId(),
                                                null,
                                                null,
                                                null,
                                                LocalDate.of(2027, 2, 10),
                                                LocalDate.of(2027, 2, 9))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        new DuplicateWorkoutPlanCommand(
                                                validStudent.getId(),
                                                "Treino\nInválido",
                                                null,
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class);

        UUID unknownStudentId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyIdForUpdate(unknownStudentId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        new DuplicateWorkoutPlanCommand(
                                                unknownStudentId, null, null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        UUID unknownPlanId = UUID.randomUUID();
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(unknownPlanId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        unknownPlanId,
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");

        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        studentScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        null,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        null,
                                        sourcePlan.getId(),
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        null,
                                        DuplicateWorkoutPlanCommand.empty()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                service.duplicate(
                                        professionalScope,
                                        ACTOR_USER_ID,
                                        sourcePlan.getId(),
                                        null))
                .isInstanceOf(NullPointerException.class);

        verify(workoutPlanRepository, never()).saveAndFlush(any());
    }

    @Test
    void resolvesCurrentWorkoutPlanOnlyWhenReleasedAndEffectiveForBothStudentAndProfessional() {
        Instant createdAt = FIXED_NOW.minusSeconds(1800);
        LocalDate todayUtc = LocalDate.ofInstant(FIXED_NOW, ZoneOffset.UTC);
        Academy academy = Academy.create("Academia Vigente", null, null, null, createdAt);
        UUID academyId = academy.getId();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User studentUser =
                User.createActive(
                        "Aluno Atual",
                        "atual@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        studentUser, academy, MembershipRole.STUDENT, createdAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        studentUser.getName(),
                        studentUser.getEmail(),
                        null,
                        createdAt);

        when(studentRepository.findByUserIdAndAcademyId(studentUser.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));

        // 1) Sem ficha RELEASED (ou caso o repositório retornasse rascunho não-RELEASED) -> vazio
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThat(service.getOwnCurrentWorkoutPlan(studentScope, studentUser.getId())).isEmpty();
        assertThat(service.getCurrentByStudent(professionalScope, student.getId())).isEmpty();

        WorkoutPlan nonReleasedGuard =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Rascunho Nunca Atual",
                        null,
                        null,
                        null,
                        null,
                        createdAt);
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(nonReleasedGuard));
        assertThat(service.getOwnCurrentWorkoutPlan(studentScope, studentUser.getId())).isEmpty();
        assertThat(service.getCurrentByStudent(professionalScope, student.getId())).isEmpty();

        // 2) RELEASED com startsOn futura -> ainda não vigente -> vazio
        WorkoutPlan futureReleased =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ciclo Futuro",
                        null,
                        null,
                        todayUtc.plusDays(1),
                        todayUtc.plusDays(30),
                        createdAt);
        futureReleased.release(FIXED_NOW.minusSeconds(60));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(futureReleased));
        assertThat(service.getOwnCurrentWorkoutPlan(studentScope, studentUser.getId())).isEmpty();
        assertThat(service.getCurrentByStudent(professionalScope, student.getId())).isEmpty();

        // 3) RELEASED expirada (endsOn < hoje UTC) -> vazio
        WorkoutPlan expiredReleased =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ciclo Expirado",
                        null,
                        null,
                        todayUtc.minusDays(30),
                        todayUtc.minusDays(1),
                        createdAt);
        expiredReleased.release(FIXED_NOW.minusSeconds(60));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(expiredReleased));
        assertThat(service.getOwnCurrentWorkoutPlan(studentScope, studentUser.getId())).isEmpty();
        assertThat(service.getCurrentByStudent(professionalScope, student.getId())).isEmpty();

        // 4) RELEASED vigente sem datas (null/null) e nos limites exatos [hoje, hoje] -> presente para ambos
        WorkoutPlan openEndedReleased =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ciclo Aberto",
                        null,
                        null,
                        null,
                        null,
                        createdAt);
        openEndedReleased.release(FIXED_NOW.minusSeconds(45));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(openEndedReleased));
        assertThat(service.getOwnCurrentWorkoutPlan(studentScope, studentUser.getId()))
                .isPresent()
                .get()
                .extracting(WorkoutPlanResponse::id)
                .isEqualTo(openEndedReleased.getId());

        WorkoutPlan boundaryReleased =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ciclo Hoje",
                        "Hipertrofia",
                        "Ativo hoje",
                        todayUtc,
                        todayUtc,
                        createdAt);
        boundaryReleased.release(FIXED_NOW.minusSeconds(30));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(boundaryReleased));
        assertThat(service.getOwnCurrentWorkoutPlan(studentScope, studentUser.getId()))
                .isPresent()
                .get()
                .satisfies(
                        res -> {
                            assertThat(res.id()).isEqualTo(boundaryReleased.getId());
                            assertThat(res.status()).isEqualTo(WorkoutPlanStatus.RELEASED);
                            assertThat(res.title()).isEqualTo("Ciclo Hoje");
                        });
        assertThat(service.getCurrentByStudent(professionalScope, student.getId()))
                .isPresent()
                .get()
                .extracting(WorkoutPlanResponse::id)
                .isEqualTo(boundaryReleased.getId());

        // 5) Profissional continua visualizando RELEASED vigente mesmo com vínculo do aluno inativo
        membership.deactivate(FIXED_NOW.minusSeconds(10));
        assertThat(service.getCurrentByStudent(professionalScope, student.getId()))
                .isPresent()
                .get()
                .extracting(WorkoutPlanResponse::id)
                .isEqualTo(boundaryReleased.getId());

        verify(workoutPlanRepository, never()).saveAndFlush(any());
        verify(workoutPlanRepository, never())
                .findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(any(), any());
    }

    @Test
    void rejectsUnauthorizedOrIneligibleAccessToCurrentWorkoutPlanQueries() {
        Instant createdAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Guards Atual", null, null, null, createdAt);
        UUID academyId = academy.getId();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User activeUser =
                User.createActive(
                        "Aluno Guard",
                        "guard.atual@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, createdAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        createdAt);

        assertThatThrownBy(() -> service.getOwnCurrentWorkoutPlan(professionalScope, activeUser.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getOwnCurrentWorkoutPlan(null, activeUser.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getOwnCurrentWorkoutPlan(studentScope, null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> service.getCurrentByStudent(studentScope, student.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getCurrentByStudent(null, student.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getCurrentByStudent(professionalScope, null))
                .isInstanceOf(NullPointerException.class);

        when(studentRepository.findByUserIdAndAcademyId(activeUser.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getOwnCurrentWorkoutPlan(studentScope, activeUser.getId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCurrentByStudent(professionalScope, student.getId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        when(studentRepository.findByUserIdAndAcademyId(activeUser.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));

        membership.deactivate(FIXED_NOW.minusSeconds(20));
        assertThatThrownBy(() -> service.getOwnCurrentWorkoutPlan(studentScope, activeUser.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não permite consultar ficha de treino.");

        UserAcademyMembership activeMembershipInactiveUser =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, createdAt);
        activeUser.deactivate();
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembershipInactiveUser));
        assertThatThrownBy(() -> service.getOwnCurrentWorkoutPlan(studentScope, activeUser.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite consultar ficha de treino.");

        User reactivatedUser =
                User.createActive(
                        "Aluno Acad Inativa",
                        "acad.inativa.atual@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        Academy inactiveAcademy =
                Academy.create("Acad Inativa Atual", null, null, null, createdAt);
        inactiveAcademy.deactivate(FIXED_NOW.minusSeconds(5));
        UserAcademyMembership inactiveAcademyMembership =
                UserAcademyMembership.grant(
                        reactivatedUser, inactiveAcademy, MembershipRole.STUDENT, createdAt);
        Student studentInInactiveAcademy =
                Student.register(
                        inactiveAcademy.getId(),
                        inactiveAcademyMembership.getId(),
                        reactivatedUser.getId(),
                        reactivatedUser.getName(),
                        reactivatedUser.getEmail(),
                        null,
                        createdAt);
        AcademyScope inactiveAcademyStudentScope =
                new AcademyScope(inactiveAcademy.getId(), Set.of(MembershipRole.STUDENT));
        when(studentRepository.findByUserIdAndAcademyId(
                        reactivatedUser.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(studentInInactiveAcademy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveAcademyMembership.getId(),
                        inactiveAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveAcademyMembership));
        assertThatThrownBy(
                        () ->
                                service.getOwnCurrentWorkoutPlan(
                                        inactiveAcademyStudentScope, reactivatedUser.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite consultar fichas de treino.");
    }

    @Test
    void returnsOrderedDaysWithBatchedExerciseCountsForOwnCurrentReleasedPlanAndEmptyWhenUnavailable() {
        Instant createdAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, createdAt);
        UUID academyId = academy.getId();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        User studentUser =
                User.createActive(
                        "Aluno Dias",
                        "dias@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(studentUser, academy, MembershipRole.STUDENT, createdAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        studentUser.getName(),
                        studentUser.getEmail(),
                        null,
                        createdAt);

        WorkoutPlan releasedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia AB",
                        "Massa muscular",
                        null,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2027, 1, 31),
                        createdAt);
        releasedPlan.release(FIXED_NOW.minusSeconds(300));
        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId, releasedPlan.getId(), "A", "Superiores", 1, "Foco peito", createdAt);
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId, releasedPlan.getId(), "B", "Inferiores", 2, null, createdAt);

        when(studentRepository.findByUserIdAndAcademyId(studentUser.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(releasedPlan));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(releasedPlan.getId(), academyId))
                .thenReturn(List.of(dayA, dayB));
        when(prescribedExerciseRepository.countByWorkoutDayIdsAndAcademyId(
                        List.of(dayA.getId(), dayB.getId()), academyId))
                .thenReturn(java.util.Map.of(dayA.getId(), 5, dayB.getId(), 3));

        Optional<List<StudentWorkoutDayResponse>> result =
                service.getOwnCurrentWorkoutPlanDays(studentScope, studentUser.getId());

        assertThat(result).isPresent();
        assertThat(result.get())
                .containsExactly(
                        new StudentWorkoutDayResponse(
                                dayA.getId(),
                                releasedPlan.getId(),
                                "A",
                                "Superiores",
                                1,
                                "Foco peito",
                                5),
                        new StudentWorkoutDayResponse(
                                dayB.getId(),
                                releasedPlan.getId(),
                                "B",
                                "Inferiores",
                                2,
                                null,
                                3));
        verify(prescribedExerciseRepository)
                .countByWorkoutDayIdsAndAcademyId(List.of(dayA.getId(), dayB.getId()), academyId);

        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThat(service.getOwnCurrentWorkoutPlanDays(studentScope, studentUser.getId()))
                .isEmpty();
    }

    @Test
    void notifiesStudentOnReleaseAndReleasedUpdateButNeverOnDraftUpdate() {
        Academy academy =
                Academy.create("Academia Notif", null, null, null, FIXED_NOW.minusSeconds(600));
        UUID academyId = academy.getId();
        AcademyScope proScope = new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User studentUser =
                User.createActive(
                        "Aluno Notif",
                        "notif@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership studentMembership =
                UserAcademyMembership.grant(
                        studentUser, academy, MembershipRole.STUDENT, FIXED_NOW.minusSeconds(300));
        Student student =
                Student.register(
                        academyId,
                        studentMembership.getId(),
                        studentUser.getId(),
                        studentUser.getName(),
                        studentUser.getEmail(),
                        null,
                        FIXED_NOW.minusSeconds(300));

        WorkoutPlan draftPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(200));
        WorkoutDay day =
                WorkoutDay.create(
                        academyId,
                        draftPlan.getId(),
                        "A",
                        "Superiores",
                        1,
                        null,
                        FIXED_NOW.minusSeconds(100));
        PrescribedExercise exercise =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        UUID.randomUUID(),
                        1,
                        3,
                        "10",
                        null,
                        60,
                        null,
                        FIXED_NOW.minusSeconds(50));

        when(workoutPlanRepository.findByIdAndAcademyId(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(draftPlan));
        when(workoutPlanRepository.findStudentIdByIdAndAcademyId(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(student.getId()));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(draftPlan));
        when(workoutPlanRepository.saveAndFlush(any(WorkoutPlan.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(studentRepository.findByIdAndAcademyIdForUpdate(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        student.getMembershipId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(studentMembership));
        when(workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(draftPlan.getId(), academyId))
                .thenReturn(List.of(day));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(day.getId()), academyId))
                .thenReturn(List.of(exercise));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.empty());

        service.update(
                proScope,
                ACTOR_USER_ID,
                draftPlan.getId(),
                new SaveWorkoutPlanCommand("Hipertrofia Draft", null, null, null, null));
        verifyNoInteractions(notificationService);

        service.release(proScope, ACTOR_USER_ID, draftPlan.getId());
        verify(notificationService)
                .notifyWorkoutPlanReleased(
                        academyId,
                        studentUser.getId(),
                        draftPlan.getId(),
                        "Hipertrofia Draft",
                        FIXED_NOW);

        service.update(
                proScope,
                ACTOR_USER_ID,
                draftPlan.getId(),
                new SaveWorkoutPlanCommand("Hipertrofia Liberada", null, null, null, null));
        verify(notificationService)
                .notifyWorkoutPlanUpdated(
                        academyId,
                        studentUser.getId(),
                        draftPlan.getId(),
                        "Hipertrofia Liberada",
                        FIXED_NOW);
    }
}

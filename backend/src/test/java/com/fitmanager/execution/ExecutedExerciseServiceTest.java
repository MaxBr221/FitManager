package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.TestPasswordHashes;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class ExecutedExerciseServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T14:00:00Z");
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STUDENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID OTHER_STUDENT_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID MEMBERSHIP_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");

    private WorkoutSessionRepository workoutSessionRepository;
    private ExecutedExerciseRepository executedExerciseRepository;
    private ExecutedSetRepository executedSetRepository;
    private ExerciseRepository exerciseRepository;
    private StudentRepository studentRepository;
    private UserAcademyMembershipRepository membershipRepository;
    private ExecutedExerciseService service;

    private AcademyScope studentScope;
    private WorkoutSession activeSession;

    @BeforeEach
    void setUp() {
        workoutSessionRepository = mock(WorkoutSessionRepository.class);
        executedExerciseRepository = mock(ExecutedExerciseRepository.class);
        executedSetRepository = mock(ExecutedSetRepository.class);
        exerciseRepository = mock(ExerciseRepository.class);
        studentRepository = mock(StudentRepository.class);
        membershipRepository = mock(UserAcademyMembershipRepository.class);

        service =
                new ExecutedExerciseService(
                        workoutSessionRepository,
                        executedExerciseRepository,
                        executedSetRepository,
                        exerciseRepository,
                        studentRepository,
                        membershipRepository,
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
        Student student = mock(Student.class);
        when(student.getId()).thenReturn(STUDENT_ID);
        when(student.getMembershipId()).thenReturn(MEMBERSHIP_ID);
        when(studentRepository.findByUserIdAndAcademyId(USER_ID, ACADEMY_ID))
                .thenReturn(Optional.of(student));

        User user =
                User.createActive(
                        "Aluno",
                        "aluno@fitmanager.local",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        Academy academy = Academy.create("Academia");
        UserAcademyMembership membership =
                UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT);
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        MEMBERSHIP_ID, ACADEMY_ID, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));

        activeSession =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, null, null, null, FIXED_NOW.minusSeconds(600));
        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(
                        activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(activeSession));
        when(executedExerciseRepository.saveAndFlush(any(ExecutedExercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(executedExerciseRepository.saveAllAndFlush(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void addsUnprescribedExerciseAppendingPositionAndRejectsInactiveOrMissingCatalogItem() {
        AcademyScope proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        UUID randomExerciseId = UUID.randomUUID();
        assertThatThrownBy(
                        () ->
                                service.add(
                                        proScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        new AddExecutedExerciseCommand(randomExerciseId, null)))
                .isInstanceOf(ForbiddenException.class);

        when(exerciseRepository.findReadableById(randomExerciseId, ACADEMY_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.add(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        new AddExecutedExerciseCommand(randomExerciseId, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        Exercise inactive =
                Exercise.createGlobal(
                        "Inativo", MuscleGroup.CHEST, Equipment.BARBELL, null, null, FIXED_NOW);
        inactive.deactivate(FIXED_NOW);
        when(exerciseRepository.findReadableById(inactive.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(inactive));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        new AddExecutedExerciseCommand(inactive.getId(), null)))
                .isInstanceOf(BusinessRuleException.class);

        Exercise active =
                Exercise.createCustom(
                        ACADEMY_ID,
                        "Crucifixo Extra",
                        MuscleGroup.CHEST,
                        Equipment.DUMBBELL,
                        null,
                        null,
                        FIXED_NOW);
        ExecutedExercise existing =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, activeSession.getId(), active.getId(), 1, null, FIXED_NOW);
        when(exerciseRepository.findReadableById(active.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(active));
        when(executedExerciseRepository.findMaxPositionByWorkoutSessionIdAndAcademyId(
                        activeSession.getId(), ACADEMY_ID))
                .thenReturn(1);

        ExecutedExerciseResponse added =
                service.add(
                        studentScope,
                        USER_ID,
                        activeSession.getId(),
                        new AddExecutedExerciseCommand(active.getId(), "  Extra no final  "));

        assertThat(added.exerciseId()).isEqualTo(active.getId());
        assertThat(added.origin()).isEqualTo(ExecutedExerciseOrigin.EXTRA);
        assertThat(added.prescribed()).isNull();
        assertThat(added.position()).isEqualTo(2);
        assertThat(added.performed().status()).isEqualTo(ExecutedExerciseStatus.PENDING);
        assertThat(added.performed().notes()).isEqualTo("Extra no final");
        assertThat(added.sets()).isEmpty();
    }

    @Test
    void updatesStatusAndNotesAtomicallyAndRejectsClosedOrOtherStudentSessions() {
        ExecutedExercise ex =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID,
                        activeSession.getId(),
                        UUID.randomUUID(),
                        1,
                        "Nota inicial",
                        FIXED_NOW.minusSeconds(120));
        when(executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                        ex.getId(), activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(ex));
        when(executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(ex.getId(), ACADEMY_ID))
                .thenReturn(List.of());

        // Notas inválidas não alteram o status (atomicidade)
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        ex.getId(),
                                        new UpdateExecutedExerciseCommand(
                                                ExecutedExerciseStatus.COMPLETED, "Nota\u000B")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(ex.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);
        assertThat(ex.getNotes()).isEqualTo("Nota inicial");

        // Atualiza status preservando notas
        ExecutedExerciseResponse completed =
                service.update(
                        studentScope,
                        USER_ID,
                        activeSession.getId(),
                        ex.getId(),
                        new UpdateExecutedExerciseCommand(ExecutedExerciseStatus.COMPLETED, null));
        assertThat(completed.performed().status()).isEqualTo(ExecutedExerciseStatus.COMPLETED);
        assertThat(completed.performed().notes()).isEqualTo("Nota inicial");

        // Limpa notas explicitamente com string vazia mantendo status
        ExecutedExerciseResponse cleared =
                service.update(
                        studentScope,
                        USER_ID,
                        activeSession.getId(),
                        ex.getId(),
                        new UpdateExecutedExerciseCommand(null, ""));
        assertThat(cleared.performed().status()).isEqualTo(ExecutedExerciseStatus.COMPLETED);
        assertThat(cleared.performed().notes()).isNull();

        // Sessão encerrada -> 422
        activeSession.complete(FIXED_NOW.minusSeconds(30));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        ex.getId(),
                                        new UpdateExecutedExerciseCommand(
                                                ExecutedExerciseStatus.SKIPPED, null)))
                .isInstanceOf(BusinessRuleException.class);

        // Sessão de outro aluno -> 404
        WorkoutSession other =
                WorkoutSession.start(ACADEMY_ID, OTHER_STUDENT_ID, null, null, null, FIXED_NOW);
        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(other.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(other));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        USER_ID,
                                        other.getId(),
                                        ex.getId(),
                                        new UpdateExecutedExerciseCommand(
                                                ExecutedExerciseStatus.SKIPPED, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deletesOnlyUnprescribedExercisesCascadingSetsAndRecompactingPositions() {
        ExecutedExercise prescribed =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID,
                        activeSession.getId(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        4,
                        "10",
                        new BigDecimal("50.00"),
                        60,
                        null,
                        FIXED_NOW);
        ExecutedExercise extra =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, activeSession.getId(), UUID.randomUUID(), 2, null, FIXED_NOW);
        ExecutedExercise third =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, activeSession.getId(), UUID.randomUUID(), 3, null, FIXED_NOW);

        when(executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                        prescribed.getId(), activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(prescribed));
        assertThatThrownBy(
                        () ->
                                service.delete(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        prescribed.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // Mesmo após ON DELETE SET NULL limpar prescribedExerciseId, snapshot impede remoção
        ReflectionTestUtils.setField(prescribed, "prescribedExerciseId", null);
        assertThatThrownBy(
                        () ->
                                service.delete(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        prescribed.getId()))
                .isInstanceOf(BusinessRuleException.class);
        verify(executedExerciseRepository, never()).delete(prescribed);

        when(executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                        extra.getId(), activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(extra));
        when(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        activeSession.getId(), ACADEMY_ID))
                .thenReturn(List.of(prescribed, third));

        service.delete(studentScope, USER_ID, activeSession.getId(), extra.getId());

        verify(executedSetRepository)
                .deleteAllByExecutedExerciseIdAndAcademyId(extra.getId(), ACADEMY_ID);
        verify(executedExerciseRepository).delete(extra);
        assertThat(prescribed.getPosition()).isEqualTo(1);
        assertThat(third.getPosition()).isEqualTo(2);

        // Remover último exercício restante (lista vazia) não falha
        when(executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                        third.getId(), activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(third));
        when(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        activeSession.getId(), ACADEMY_ID))
                .thenReturn(List.of());
        service.delete(studentScope, USER_ID, activeSession.getId(), third.getId());
        verify(executedExerciseRepository).delete(third);

        // Sessão encerrada bloqueia add e delete (422)
        activeSession.complete(FIXED_NOW.plusSeconds(10));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        new AddExecutedExerciseCommand(UUID.randomUUID(), null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.delete(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        extra.getId()))
                .isInstanceOf(BusinessRuleException.class);
    }
}

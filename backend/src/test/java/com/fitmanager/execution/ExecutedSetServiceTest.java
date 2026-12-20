package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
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

@Tag("unit")
class ExecutedSetServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T14:00:00Z");
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STUDENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID MEMBERSHIP_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");

    private WorkoutSessionRepository workoutSessionRepository;
    private ExecutedExerciseRepository executedExerciseRepository;
    private ExecutedSetRepository executedSetRepository;
    private ExecutedSetService service;

    private AcademyScope studentScope;
    private WorkoutSession activeSession;
    private ExecutedExercise exercise;

    @BeforeEach
    void setUp() {
        workoutSessionRepository = mock(WorkoutSessionRepository.class);
        executedExerciseRepository = mock(ExecutedExerciseRepository.class);
        executedSetRepository = mock(ExecutedSetRepository.class);
        StudentRepository studentRepository = mock(StudentRepository.class);
        UserAcademyMembershipRepository membershipRepository =
                mock(UserAcademyMembershipRepository.class);

        service =
                new ExecutedSetService(
                        workoutSessionRepository,
                        executedExerciseRepository,
                        executedSetRepository,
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
        exercise =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, activeSession.getId(), UUID.randomUUID(), 1, null, FIXED_NOW);

        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(
                        activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(activeSession));
        when(executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                        exercise.getId(), activeSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(exercise));
        when(executedSetRepository.saveAndFlush(any(ExecutedSet.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(executedSetRepository.saveAllAndFlush(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void addsUpdatesAndDeletesSetsWithContiguousRenumberingWithoutChangingExerciseStatus() {
        ExecutedSet s1 =
                ExecutedSet.create(
                        ACADEMY_ID,
                        exercise.getId(),
                        1,
                        12,
                        new BigDecimal("40.00"),
                        true,
                        null,
                        FIXED_NOW);
        when(executedSetRepository.findMaxSetNumberByExecutedExerciseIdAndAcademyId(
                        exercise.getId(), ACADEMY_ID))
                .thenReturn(1);

        ExecutedSetResponse added =
                service.add(
                        studentScope,
                        USER_ID,
                        activeSession.getId(),
                        exercise.getId(),
                        new SaveExecutedSetCommand(
                                10, new BigDecimal("45.00"), true, "  Boa série  "));

        assertThat(added.setNumber()).isEqualTo(2);
        assertThat(added.performedReps()).isEqualTo(10);
        assertThat(added.performedLoadKg()).isEqualByComparingTo("45.00");
        assertThat(added.completed()).isTrue();
        assertThat(added.notes()).isEqualTo("Boa série");
        assertThat(exercise.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);

        when(executedSetRepository.findByIdAndExecutedExerciseIdAndAcademyId(
                        s1.getId(), exercise.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(s1));
        ExecutedSetResponse updated =
                service.update(
                        studentScope,
                        USER_ID,
                        activeSession.getId(),
                        exercise.getId(),
                        s1.getId(),
                        new SaveExecutedSetCommand(8, new BigDecimal("50.00"), false, null));
        assertThat(updated.performedReps()).isEqualTo(8);
        assertThat(updated.performedLoadKg()).isEqualByComparingTo("50.00");
        assertThat(updated.completed()).isFalse();

        ExecutedSet s3 =
                ExecutedSet.create(
                        ACADEMY_ID,
                        exercise.getId(),
                        3,
                        8,
                        new BigDecimal("50.00"),
                        true,
                        null,
                        FIXED_NOW);
        when(executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                        exercise.getId(), ACADEMY_ID))
                .thenReturn(List.of(s3));

        service.delete(studentScope, USER_ID, activeSession.getId(), exercise.getId(), s1.getId());
        verify(executedSetRepository).delete(s1);
        assertThat(s3.getSetNumber()).isEqualTo(1);
    }

    @Test
    void rejectsMissingSetOrClosedSessionMutations() {
        UUID missingSetId = UUID.randomUUID();
        when(executedSetRepository.findByIdAndExecutedExerciseIdAndAcademyId(
                        missingSetId, exercise.getId(), ACADEMY_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.delete(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        exercise.getId(),
                                        missingSetId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        exercise.getId(),
                                        missingSetId,
                                        new SaveExecutedSetCommand(10, null, true, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        // Limpeza de notas e atomicidade de nota inválida na atualização
        ExecutedSet existing =
                ExecutedSet.create(
                        ACADEMY_ID, exercise.getId(), 1, 10, new BigDecimal("40.00"), true, "OK", FIXED_NOW);
        when(executedSetRepository.findByIdAndExecutedExerciseIdAndAcademyId(
                        existing.getId(), exercise.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(existing));
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        exercise.getId(),
                                        existing.getId(),
                                        new SaveExecutedSetCommand(12, null, false, "\u000B")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(existing.getPerformedReps()).isEqualTo(10);
        assertThat(existing.getNotes()).isEqualTo("OK");

        ExecutedSetResponse cleared =
                service.update(
                        studentScope,
                        USER_ID,
                        activeSession.getId(),
                        exercise.getId(),
                        existing.getId(),
                        new SaveExecutedSetCommand(12, null, true, "   "));
        assertThat(cleared.notes()).isNull();

        // Remover última série restante (lista vazia)
        when(executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                        exercise.getId(), ACADEMY_ID))
                .thenReturn(List.of());
        service.delete(
                studentScope, USER_ID, activeSession.getId(), exercise.getId(), existing.getId());

        // Sessão encerrada bloqueia add, update e delete (422)
        activeSession.cancel(FIXED_NOW.minusSeconds(10));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        exercise.getId(),
                                        new SaveExecutedSetCommand(10, null, true, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        exercise.getId(),
                                        existing.getId(),
                                        new SaveExecutedSetCommand(10, null, true, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.delete(
                                        studentScope,
                                        USER_ID,
                                        activeSession.getId(),
                                        exercise.getId(),
                                        existing.getId()))
                .isInstanceOf(BusinessRuleException.class);
    }
}

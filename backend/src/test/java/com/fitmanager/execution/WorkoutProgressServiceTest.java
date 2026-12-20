package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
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
class WorkoutProgressServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T15:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STUDENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID MEMBERSHIP_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID EXERCISE_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

    private WorkoutSessionRepository workoutSessionRepository;
    private ExecutedExerciseRepository executedExerciseRepository;
    private ExecutedSetRepository executedSetRepository;
    private StudentRepository studentRepository;
    private UserAcademyMembershipRepository membershipRepository;
    private WorkoutProgressService service;

    private AcademyScope studentScope;
    private AcademyScope proScope;

    @BeforeEach
    void setUp() {
        workoutSessionRepository = mock(WorkoutSessionRepository.class);
        executedExerciseRepository = mock(ExecutedExerciseRepository.class);
        executedSetRepository = mock(ExecutedSetRepository.class);
        studentRepository = mock(StudentRepository.class);
        membershipRepository = mock(UserAcademyMembershipRepository.class);

        service =
                new WorkoutProgressService(
                        workoutSessionRepository,
                        executedExerciseRepository,
                        executedSetRepository,
                        studentRepository,
                        membershipRepository,
                        FIXED_CLOCK);

        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));

        Student student = mock(Student.class);
        when(student.getId()).thenReturn(STUDENT_ID);
        when(student.getMembershipId()).thenReturn(MEMBERSHIP_ID);
        when(studentRepository.findByUserIdAndAcademyId(USER_ID, ACADEMY_ID))
                .thenReturn(Optional.of(student));
        when(studentRepository.findByIdAndAcademyId(STUDENT_ID, ACADEMY_ID))
                .thenReturn(Optional.of(student));

        User user =
                User.createActive(
                        "Aluno",
                        "aluno@fitmanager.local",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        Academy academy = Academy.create("Academia");
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT);
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        MEMBERSHIP_ID, ACADEMY_ID, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));
    }

    @Test
    void loadsFrequencyAndProgressionInBatchWithoutNPlusOne() {
        Instant expectedFrom = Instant.parse("2026-11-21T00:00:00Z");
        WorkoutSession s1 =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, null, null, null, Instant.parse("2026-12-19T10:00:00Z"));
        s1.complete(Instant.parse("2026-12-19T11:00:00Z"));
        when(workoutSessionRepository.findCompletedInRangeByStudentIdAndAcademyId(
                        ACADEMY_ID, STUDENT_ID, expectedFrom, FIXED_NOW))
                .thenReturn(List.of(s1));

        WorkoutFrequencyResponse freq = service.getOwnFrequency(studentScope, USER_ID, null, null);
        assertThat(freq.totalCompletedSessions()).isEqualTo(1);
        assertThat(freq.currentStreakDays()).isEqualTo(1);
        verify(workoutSessionRepository, times(1))
                .findCompletedInRangeByStudentIdAndAcademyId(
                        ACADEMY_ID, STUDENT_ID, expectedFrom, FIXED_NOW);
        verifyNoInteractions(executedExerciseRepository, executedSetRepository);

        UUID exRowId = UUID.randomUUID();
        WorkoutSessionExerciseProjection projection =
                new WorkoutSessionExerciseProjection(
                        s1.getId(), s1.getStartedAt(), exRowId);
        ExecutedSet set1 =
                ExecutedSet.create(
                        ACADEMY_ID, exRowId, 1, 10, new BigDecimal("50.00"), true, null, s1.getStartedAt());
        when(executedExerciseRepository.findCompletedSessionExercisesByExerciseInRange(
                        ACADEMY_ID, STUDENT_ID, EXERCISE_ID, expectedFrom, FIXED_NOW))
                .thenReturn(List.of(projection));
        when(executedSetRepository.findAllCompletedByExecutedExerciseIdInAndAcademyId(
                        List.of(exRowId), ACADEMY_ID))
                .thenReturn(List.of(set1));

        ExerciseProgressionResponse prog =
                service.getOwnExerciseProgression(studentScope, USER_ID, EXERCISE_ID, null, null);
        assertThat(prog.totalSessions()).isEqualTo(1);
        assertThat(prog.overallMaxLoadKg()).isEqualByComparingTo("50.00");
        verify(executedExerciseRepository, times(1))
                .findCompletedSessionExercisesByExerciseInRange(
                        ACADEMY_ID, STUDENT_ID, EXERCISE_ID, expectedFrom, FIXED_NOW);
        verify(executedSetRepository, times(1))
                .findAllCompletedByExecutedExerciseIdInAndAcademyId(
                        List.of(exRowId), ACADEMY_ID);
    }

    @Test
    void skipsSetQueryWhenNoExercisesAndAllowsProfessionalReadWithoutActiveMembership() {
        Instant expectedFrom = Instant.parse("2026-11-21T00:00:00Z");
        when(executedExerciseRepository.findCompletedSessionExercisesByExerciseInRange(
                        ACADEMY_ID, STUDENT_ID, EXERCISE_ID, expectedFrom, FIXED_NOW))
                .thenReturn(List.of());

        ExerciseProgressionResponse empty =
                service.getStudentExerciseProgression(proScope, STUDENT_ID, EXERCISE_ID, null, null);
        assertThat(empty.points()).isEmpty();
        verifyNoInteractions(executedSetRepository, membershipRepository);

        assertThatThrownBy(() -> service.getOwnFrequency(proScope, USER_ID, null, null))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () -> service.getOwnExerciseProgression(proScope, USER_ID, EXERCISE_ID, null, null))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getStudentFrequency(studentScope, STUDENT_ID, null, null))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                service.getStudentExerciseProgression(
                                        studentScope, STUDENT_ID, EXERCISE_ID, null, null))
                .isInstanceOf(ForbiddenException.class);

        UUID missingStudentId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingStudentId, ACADEMY_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () -> service.getStudentFrequency(proScope, missingStudentId, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

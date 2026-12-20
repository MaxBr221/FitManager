package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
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
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@Tag("unit")
class WorkoutSessionHistoryServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T16:00:00Z");
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STUDENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID OTHER_STUDENT_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID MEMBERSHIP_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID EXERCISE_ID = UUID.fromString("66666666-6666-6666-6666-666666666666");

    private WorkoutSessionRepository workoutSessionRepository;
    private ExecutedExerciseRepository executedExerciseRepository;
    private ExecutedSetRepository executedSetRepository;
    private StudentRepository studentRepository;
    private UserAcademyMembershipRepository membershipRepository;
    private WorkoutSessionHistoryService service;

    private AcademyScope studentScope;
    private AcademyScope proScope;
    private Student student;

    @BeforeEach
    void setUp() {
        workoutSessionRepository = mock(WorkoutSessionRepository.class);
        executedExerciseRepository = mock(ExecutedExerciseRepository.class);
        executedSetRepository = mock(ExecutedSetRepository.class);
        studentRepository = mock(StudentRepository.class);
        membershipRepository = mock(UserAcademyMembershipRepository.class);

        service =
                new WorkoutSessionHistoryService(
                        workoutSessionRepository,
                        executedExerciseRepository,
                        executedSetRepository,
                        studentRepository,
                        membershipRepository);

        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        student = mock(Student.class);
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
    void listsOwnHistoryWithBatchedSummariesAndHandlesEmptyPages() {
        WorkoutSessionHistoryQuery query =
                new WorkoutSessionHistoryQuery(
                        WorkoutSessionStatus.COMPLETED, null, null, null, 0, 20);
        WorkoutSession s1 =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, null, null, "Treino 1", FIXED_NOW.minusSeconds(7200));
        s1.complete(FIXED_NOW.minusSeconds(3600));
        WorkoutSession s2 =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, null, null, "Vazio", FIXED_NOW.minusSeconds(1800));
        s2.complete(FIXED_NOW.minusSeconds(1200));

        ExecutedExercise ex1 =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID,
                        s1.getId(),
                        EXERCISE_ID,
                        UUID.randomUUID(),
                        1,
                        3,
                        "10",
                        new BigDecimal("50.00"),
                        60,
                        null,
                        FIXED_NOW);
        ex1.markCompleted(FIXED_NOW);
        ExecutedSet set1 =
                ExecutedSet.create(
                        ACADEMY_ID, ex1.getId(), 1, 10, new BigDecimal("55.00"), true, null, FIXED_NOW);

        when(workoutSessionRepository.searchHistory(ACADEMY_ID, STUDENT_ID, query))
                .thenReturn(new PageImpl<>(List.of(s2, s1), PageRequest.of(0, 20), 2));
        when(executedExerciseRepository.findAllByWorkoutSessionIdInAndAcademyId(
                        List.of(s2.getId(), s1.getId()), ACADEMY_ID))
                .thenReturn(List.of(ex1));
        when(executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                        List.of(ex1.getId()), ACADEMY_ID))
                .thenReturn(List.of(set1));

        WorkoutSessionHistoryPageResponse page = service.listOwn(studentScope, USER_ID, query);
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.items()).hasSize(2);
        assertThat(page.items().get(0).id()).isEqualTo(s2.getId());
        assertThat(page.items().get(0).summary())
                .isEqualTo(new WorkoutSessionSummaryResponse(0, 0, 0, 0, 0, null));
        assertThat(page.items().get(1).id()).isEqualTo(s1.getId());
        assertThat(page.items().get(1).summary().prescribedExercisesCount()).isEqualTo(1);
        assertThat(page.items().get(1).summary().completedPrescribedExercisesCount()).isEqualTo(1);
        assertThat(page.items().get(1).summary().completedSetsCount()).isEqualTo(1);
        assertThat(page.items().get(1).summary().totalVolumeKg())
                .isEqualByComparingTo("550.00");
        verify(executedExerciseRepository, times(1))
                .findAllByWorkoutSessionIdInAndAcademyId(
                        List.of(s2.getId(), s1.getId()), ACADEMY_ID);
        verify(executedSetRepository, times(1))
                .findAllByExecutedExerciseIdInAndAcademyId(List.of(ex1.getId()), ACADEMY_ID);

        // Página vazia não chama consultas em lote de exercícios/séries
        clearInvocations(executedExerciseRepository, executedSetRepository);
        WorkoutSessionHistoryQuery emptyQuery =
                new WorkoutSessionHistoryQuery(null, null, null, null, 1, 20);
        when(workoutSessionRepository.searchHistory(ACADEMY_ID, STUDENT_ID, emptyQuery))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 20), 0));
        WorkoutSessionHistoryPageResponse empty = service.listOwn(studentScope, USER_ID, emptyQuery);
        assertThat(empty.items()).isEmpty();
        assertThat(empty.totalElements()).isZero();
        verifyNoInteractions(executedExerciseRepository, executedSetRepository);
    }

    @Test
    void enforcesRolesAndAllowsProfessionalReadEvenWithoutActiveMembershipCheck() {
        WorkoutSessionHistoryQuery query =
                new WorkoutSessionHistoryQuery(null, null, null, null, 0, 10);

        assertThatThrownBy(() -> service.listOwn(proScope, USER_ID, query))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.listByStudent(studentScope, STUDENT_ID, query))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getByStudentAndId(studentScope, STUDENT_ID, UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);

        when(workoutSessionRepository.searchHistory(ACADEMY_ID, STUDENT_ID, query))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        WorkoutSessionHistoryPageResponse profList =
                service.listByStudent(proScope, STUDENT_ID, query);
        assertThat(profList.items()).isEmpty();
        verifyNoInteractions(membershipRepository);

        UUID missingStudentId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingStudentId, ACADEMY_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.listByStudent(proScope, missingStudentId, query))
                .isInstanceOf(ResourceNotFoundException.class);

        WorkoutSession owned =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, "Detalhe", FIXED_NOW);
        when(workoutSessionRepository.findByIdAndAcademyId(owned.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(owned));
        when(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        owned.getId(), ACADEMY_ID))
                .thenReturn(List.of());
        WorkoutSessionResponse detail =
                service.getByStudentAndId(proScope, STUDENT_ID, owned.getId());
        assertThat(detail.id()).isEqualTo(owned.getId());
        verify(executedExerciseRepository)
                .findAllByWorkoutSessionIdAndAcademyId(owned.getId(), ACADEMY_ID);

        WorkoutSession otherStudentSession =
                WorkoutSession.start(ACADEMY_ID, OTHER_STUDENT_ID, null, null, null, FIXED_NOW);
        when(workoutSessionRepository.findByIdAndAcademyId(
                        otherStudentSession.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(otherStudentSession));
        assertThatThrownBy(
                        () ->
                                service.getByStudentAndId(
                                        proScope, STUDENT_ID, otherStudentSession.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

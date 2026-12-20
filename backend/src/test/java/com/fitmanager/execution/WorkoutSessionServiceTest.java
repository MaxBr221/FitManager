package com.fitmanager.execution;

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
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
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
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

@Tag("unit")
class WorkoutSessionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final LocalDate TODAY_UTC = LocalDate.of(2026, 12, 20);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STUDENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID MEMBERSHIP_ID =
            UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID OTHER_STUDENT_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID EXERCISE_1_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID EXERCISE_2_ID =
            UUID.fromString("66666666-6666-6666-6666-666666666666");

    private WorkoutSessionRepository workoutSessionRepository;
    private ExecutedExerciseRepository executedExerciseRepository;
    private ExecutedSetRepository executedSetRepository;
    private StudentRepository studentRepository;
    private UserAcademyMembershipRepository membershipRepository;
    private WorkoutPlanRepository workoutPlanRepository;
    private WorkoutDayRepository workoutDayRepository;
    private PrescribedExerciseRepository prescribedExerciseRepository;
    private WorkoutSessionService service;

    private AcademyScope studentScope;
    private Student student;
    private UserAcademyMembership activeMembership;

    @BeforeEach
    void setUp() {
        workoutSessionRepository = mock(WorkoutSessionRepository.class);
        executedExerciseRepository = mock(ExecutedExerciseRepository.class);
        executedSetRepository = mock(ExecutedSetRepository.class);
        studentRepository = mock(StudentRepository.class);
        membershipRepository = mock(UserAcademyMembershipRepository.class);
        workoutPlanRepository = mock(WorkoutPlanRepository.class);
        workoutDayRepository = mock(WorkoutDayRepository.class);
        prescribedExerciseRepository = mock(PrescribedExerciseRepository.class);

        service =
                new WorkoutSessionService(
                        workoutSessionRepository,
                        executedExerciseRepository,
                        executedSetRepository,
                        studentRepository,
                        membershipRepository,
                        workoutPlanRepository,
                        workoutDayRepository,
                        prescribedExerciseRepository,
                        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
        student = mock(Student.class);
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
        activeMembership = UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT);
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        MEMBERSHIP_ID, ACADEMY_ID, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));

        when(workoutSessionRepository.saveAndFlush(any(WorkoutSession.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(executedExerciseRepository.saveAllAndFlush(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void startsSessionFromReleasedEffectiveWorkoutDayAndSnapshotsPrescribedExercises() {
        WorkoutPlan releasedPlan =
                createPlan(STUDENT_ID, TODAY_UTC.minusDays(2), TODAY_UTC.plusDays(10));
        releasedPlan.release(FIXED_NOW.minusSeconds(3600));
        WorkoutDay day =
                WorkoutDay.create(
                        ACADEMY_ID,
                        releasedPlan.getId(),
                        "A",
                        "Superiores",
                        1,
                        null,
                        FIXED_NOW.minusSeconds(3600));
        PrescribedExercise item1 =
                PrescribedExercise.create(
                        ACADEMY_ID,
                        day.getId(),
                        EXERCISE_1_ID,
                        2,
                        4,
                        "8-12",
                        new BigDecimal("60.00"),
                        90,
                        "Cadência controlada",
                        FIXED_NOW.minusSeconds(3600));
        PrescribedExercise item2 =
                PrescribedExercise.create(
                        ACADEMY_ID,
                        day.getId(),
                        EXERCISE_2_ID,
                        5,
                        3,
                        "12-15",
                        null,
                        60,
                        null,
                        FIXED_NOW.minusSeconds(3600));

        stubDayAndLockedPlan(day, releasedPlan);
        when(workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                        STUDENT_ID, ACADEMY_ID, WorkoutSessionStatus.IN_PROGRESS))
                .thenReturn(false);
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        day.getId(), ACADEMY_ID))
                .thenReturn(List.of(item1, item2));

        WorkoutSessionResponse response =
                service.start(
                        studentScope,
                        USER_ID,
                        new StartWorkoutSessionCommand(day.getId(), "  Bora treinar!  "));

        assertThat(response.id()).isNotNull();
        assertThat(response.studentId()).isEqualTo(STUDENT_ID);
        assertThat(response.workoutPlanId()).isEqualTo(releasedPlan.getId());
        assertThat(response.workoutDayId()).isEqualTo(day.getId());
        assertThat(response.status()).isEqualTo(WorkoutSessionStatus.IN_PROGRESS);
        assertThat(response.startedAt()).isEqualTo(FIXED_NOW);
        assertThat(response.notes()).isEqualTo("Bora treinar!");
        assertThat(response.exercises()).hasSize(2);
        assertThat(response.exercises().get(0).position()).isEqualTo(1);
        assertThat(response.exercises().get(0).origin()).isEqualTo(ExecutedExerciseOrigin.PRESCRIBED);
        assertThat(response.exercises().get(0).prescribed().prescribedExerciseId())
                .isEqualTo(item1.getId());
        assertThat(response.exercises().get(0).performed().status())
                .isEqualTo(ExecutedExerciseStatus.PENDING);
        assertThat(response.exercises().get(1).position()).isEqualTo(2);
        assertThat(response.exercises().get(1).prescribed().loadKg()).isNull();
        assertThat(response.summary().prescribedExercisesCount()).isEqualTo(2);
        assertThat(response.summary().extraExercisesCount()).isZero();
    }

    @Test
    void startsUnlinkedSessionAndEmptyWorkoutDayWithoutCreatingExecutedExercises() {
        when(workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                        STUDENT_ID, ACADEMY_ID, WorkoutSessionStatus.IN_PROGRESS))
                .thenReturn(false);

        WorkoutSessionResponse free =
                service.start(
                        studentScope,
                        USER_ID,
                        new StartWorkoutSessionCommand(null, "Treino livre"));
        assertThat(free.workoutPlanId()).isNull();
        assertThat(free.workoutDayId()).isNull();
        assertThat(free.exercises()).isEmpty();
        verifyNoInteractions(workoutDayRepository, workoutPlanRepository, prescribedExerciseRepository);

        WorkoutPlan releasedPlan = createPlan(STUDENT_ID, null, null);
        releasedPlan.release(FIXED_NOW.minusSeconds(100));
        WorkoutDay emptyDay =
                WorkoutDay.create(
                        ACADEMY_ID, releasedPlan.getId(), "A", "Vazio", 1, null, FIXED_NOW);
        stubDayAndLockedPlan(emptyDay, releasedPlan);
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        emptyDay.getId(), ACADEMY_ID))
                .thenReturn(List.of());

        WorkoutSessionResponse fromEmptyDay =
                service.start(
                        studentScope,
                        USER_ID,
                        new StartWorkoutSessionCommand(emptyDay.getId(), null));
        assertThat(fromEmptyDay.workoutDayId()).isEqualTo(emptyDay.getId());
        assertThat(fromEmptyDay.exercises()).isEmpty();
        verify(executedExerciseRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void enforcesStudentEligibilityAntiEnumerationPlanValidityAndConflictOnStart() {
        AcademyScope proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        assertThatThrownBy(
                        () ->
                                service.start(
                                        proScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(null, null)))
                .isInstanceOf(ForbiddenException.class);

        activeMembership.deactivate();
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(null, null)))
                .isInstanceOf(BusinessRuleException.class);
        activeMembership.reactivate();

        UUID missingDayId = UUID.randomUUID();
        when(workoutDayRepository.findByIdAndAcademyId(missingDayId, ACADEMY_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(missingDayId, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        WorkoutPlan otherStudentPlan = createPlan(OTHER_STUDENT_ID, null, null);
        otherStudentPlan.release(FIXED_NOW.minusSeconds(100));
        WorkoutDay otherDay =
                WorkoutDay.create(
                        ACADEMY_ID, otherStudentPlan.getId(), "A", "Alheio", 1, null, FIXED_NOW);
        stubDayAndLockedPlan(otherDay, otherStudentPlan);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(otherDay.getId(), null)))
                .isInstanceOf(ResourceNotFoundException.class);

        // Rascunho, arquivada, expirada e futura retornam 422
        WorkoutPlan draftPlan = createPlan(STUDENT_ID, null, null);
        WorkoutDay draftDay =
                WorkoutDay.create(ACADEMY_ID, draftPlan.getId(), "A", "Rascunho", 1, null, FIXED_NOW);
        stubDayAndLockedPlan(draftDay, draftPlan);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(draftDay.getId(), null)))
                .isInstanceOf(BusinessRuleException.class);

        WorkoutPlan archivedPlan = createPlan(STUDENT_ID, null, null);
        archivedPlan.archive(FIXED_NOW.minusSeconds(100));
        WorkoutDay archivedDay =
                WorkoutDay.create(
                        ACADEMY_ID, archivedPlan.getId(), "A", "Arquivado", 1, null, FIXED_NOW);
        stubDayAndLockedPlan(archivedDay, archivedPlan);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(archivedDay.getId(), null)))
                .isInstanceOf(BusinessRuleException.class);

        WorkoutPlan expiredPlan =
                createPlan(STUDENT_ID, TODAY_UTC.minusDays(30), TODAY_UTC.minusDays(1));
        expiredPlan.release(FIXED_NOW.minusSeconds(10000));
        WorkoutDay expiredDay =
                WorkoutDay.create(
                        ACADEMY_ID, expiredPlan.getId(), "A", "Expirado", 1, null, FIXED_NOW);
        stubDayAndLockedPlan(expiredDay, expiredPlan);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(expiredDay.getId(), null)))
                .isInstanceOf(BusinessRuleException.class);

        WorkoutPlan futurePlan =
                createPlan(STUDENT_ID, TODAY_UTC.plusDays(1), TODAY_UTC.plusDays(30));
        futurePlan.release(FIXED_NOW.minusSeconds(1000));
        WorkoutDay futureDay =
                WorkoutDay.create(
                        ACADEMY_ID, futurePlan.getId(), "A", "Futura", 1, null, FIXED_NOW);
        stubDayAndLockedPlan(futureDay, futurePlan);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(futureDay.getId(), null)))
                .isInstanceOf(BusinessRuleException.class);

        // Pré-checagem -> 409
        when(workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                        STUDENT_ID, ACADEMY_ID, WorkoutSessionStatus.IN_PROGRESS))
                .thenReturn(true);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(null, null)))
                .isInstanceOf(ConflictException.class);

        // Corrida concorrente 23505 -> 409; erro de integridade distinto é relançado
        when(workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                        STUDENT_ID, ACADEMY_ID, WorkoutSessionStatus.IN_PROGRESS))
                .thenReturn(false);
        when(workoutSessionRepository.saveAndFlush(any(WorkoutSession.class)))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "duplicate",
                                new SQLException(
                                        "ERROR: duplicate key value violates unique constraint"
                                                + " \"uq_workout_sessions_in_progress_student\"",
                                        "23505")));
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(null, null)))
                .isInstanceOf(ConflictException.class);

        DataIntegrityViolationException fkError =
                new DataIntegrityViolationException(
                        "fk",
                        new SQLException("violates foreign key constraint \"fk_other\"", "23503"));
        when(workoutSessionRepository.saveAndFlush(any(WorkoutSession.class))).thenThrow(fkError);
        assertThatThrownBy(
                        () ->
                                service.start(
                                        studentScope,
                                        USER_ID,
                                        new StartWorkoutSessionCommand(null, null)))
                .isSameAs(fkError);
    }

    @Test
    void readsActiveAndOwnedSessionAndHidesOtherStudentSessions() {
        when(workoutSessionRepository.findInProgressByStudentIdAndAcademyId(STUDENT_ID, ACADEMY_ID))
                .thenReturn(Optional.empty());
        assertThat(service.getActive(studentScope, USER_ID)).isEmpty();

        WorkoutSession active =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, "Ativa", FIXED_NOW);
        when(workoutSessionRepository.findInProgressByStudentIdAndAcademyId(STUDENT_ID, ACADEMY_ID))
                .thenReturn(Optional.of(active));
        when(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        active.getId(), ACADEMY_ID))
                .thenReturn(List.of());

        assertThat(service.getActive(studentScope, USER_ID))
                .isPresent()
                .get()
                .extracting(WorkoutSessionResponse::id)
                .isEqualTo(active.getId());

        when(workoutSessionRepository.findByIdAndAcademyId(active.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(active));
        assertThat(service.getById(studentScope, USER_ID, active.getId()).id())
                .isEqualTo(active.getId());

        WorkoutSession other =
                WorkoutSession.start(ACADEMY_ID, OTHER_STUDENT_ID, null, null, "Alheia", FIXED_NOW);
        when(workoutSessionRepository.findByIdAndAcademyId(other.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.getById(studentScope, USER_ID, other.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void completesAndCancelsPreservingUpdatingOrClearingNotesAtomicallyAndRejectsTerminal() {
        WorkoutSession futureStarted =
                WorkoutSession.start(
                        ACADEMY_ID,
                        STUDENT_ID,
                        null,
                        null,
                        "Original",
                        FIXED_NOW.plusSeconds(120));
        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(
                        futureStarted.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(futureStarted));
        assertThatThrownBy(
                        () ->
                                service.complete(
                                        studentScope,
                                        USER_ID,
                                        futureStarted.getId(),
                                        new CloseWorkoutSessionCommand("Nova")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(futureStarted.getNotes()).isEqualTo("Original");
        assertThat(futureStarted.isInProgress()).isTrue();

        WorkoutSession session =
                WorkoutSession.start(
                        ACADEMY_ID,
                        STUDENT_ID,
                        null,
                        null,
                        "Nota inicial",
                        FIXED_NOW.minusSeconds(600));
        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(session.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(session));
        when(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        session.getId(), ACADEMY_ID))
                .thenReturn(List.of());

        assertThatThrownBy(
                        () ->
                                service.complete(
                                        studentScope,
                                        USER_ID,
                                        session.getId(),
                                        new CloseWorkoutSessionCommand("Nota\u0007ruim")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(session.isInProgress()).isTrue();
        assertThat(session.getNotes()).isEqualTo("Nota inicial");

        WorkoutSessionResponse completed =
                service.complete(studentScope, USER_ID, session.getId(), null);
        assertThat(completed.status()).isEqualTo(WorkoutSessionStatus.COMPLETED);
        assertThat(completed.completedAt()).isEqualTo(FIXED_NOW);
        assertThat(completed.notes()).isEqualTo("Nota inicial");

        assertThatThrownBy(
                        () ->
                                service.cancel(
                                        studentScope,
                                        USER_ID,
                                        session.getId(),
                                        new CloseWorkoutSessionCommand("Tarde demais")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(session.getStatus()).isEqualTo(WorkoutSessionStatus.COMPLETED);
        assertThat(session.getCompletedAt()).isEqualTo(FIXED_NOW);
        assertThat(session.getCancelledAt()).isNull();
        assertThat(session.getNotes()).isEqualTo("Nota inicial");

        // Cancelamento limpando explicitamente notas com string vazia e rejeição pós-cancelamento
        WorkoutSession toCancel =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, null, null, "Inicial", FIXED_NOW.minusSeconds(60));
        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(toCancel.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(toCancel));
        when(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        toCancel.getId(), ACADEMY_ID))
                .thenReturn(List.of());

        WorkoutSessionResponse cancelled =
                service.cancel(
                        studentScope,
                        USER_ID,
                        toCancel.getId(),
                        new CloseWorkoutSessionCommand(""));
        assertThat(cancelled.status()).isEqualTo(WorkoutSessionStatus.CANCELLED);
        assertThat(cancelled.cancelledAt()).isEqualTo(FIXED_NOW);
        assertThat(cancelled.notes()).isNull();

        assertThatThrownBy(
                        () ->
                                service.complete(
                                        studentScope,
                                        USER_ID,
                                        toCancel.getId(),
                                        new CloseWorkoutSessionCommand("Reabrir")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(toCancel.getStatus()).isEqualTo(WorkoutSessionStatus.CANCELLED);
        assertThat(toCancel.getNotes()).isNull();

        WorkoutSession other =
                WorkoutSession.start(ACADEMY_ID, OTHER_STUDENT_ID, null, null, null, FIXED_NOW);
        when(workoutSessionRepository.findByIdAndAcademyIdForUpdate(other.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.complete(studentScope, USER_ID, other.getId(), null))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(workoutSessionRepository, never()).saveAndFlush(other);
    }

    private void stubDayAndLockedPlan(WorkoutDay day, WorkoutPlan plan) {
        when(workoutDayRepository.findByIdAndAcademyId(day.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(day));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(plan.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(plan));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        day.getId(), plan.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(day));
    }

    private WorkoutPlan createPlan(UUID studentId, LocalDate startsOn, LocalDate endsOn) {
        return WorkoutPlan.createDraft(
                ACADEMY_ID,
                studentId,
                USER_ID,
                null,
                "Ficha AB",
                null,
                null,
                startsOn,
                endsOn,
                FIXED_NOW.minusSeconds(7200));
    }
}

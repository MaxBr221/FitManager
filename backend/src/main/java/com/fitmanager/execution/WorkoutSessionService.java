package com.fitmanager.execution;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.persistence.UniqueConstraintSupport;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de início, consulta própria, conclusão e cancelamento de Sessões de Treino pelo
 * aluno autenticado no respectivo {@link AcademyScope} (EVO-02, ADR-0001).
 */
@Service
@Transactional
public class WorkoutSessionService {

    static final String ACTIVE_SESSION_UNIQUE_INDEX = "uq_workout_sessions_in_progress_student";
    static final String WORKOUT_DAY_NOT_FOUND_MESSAGE = "Divisão de treino não encontrada.";
    static final String ACTIVE_SESSION_CONFLICT_MESSAGE =
            "O aluno já possui uma sessão de treino em andamento.";

    private final WorkoutSessionRepository workoutSessionRepository;
    private final ExecutedExerciseRepository executedExerciseRepository;
    private final ExecutedSetRepository executedSetRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final WorkoutPlanRepository workoutPlanRepository;
    private final WorkoutDayRepository workoutDayRepository;
    private final PrescribedExerciseRepository prescribedExerciseRepository;
    private final Clock clock;

    public WorkoutSessionService(
            WorkoutSessionRepository workoutSessionRepository,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            WorkoutPlanRepository workoutPlanRepository,
            WorkoutDayRepository workoutDayRepository,
            PrescribedExerciseRepository prescribedExerciseRepository,
            Clock clock) {
        this.workoutSessionRepository =
                Objects.requireNonNull(
                        workoutSessionRepository, "workoutSessionRepository não pode ser nulo.");
        this.executedExerciseRepository =
                Objects.requireNonNull(
                        executedExerciseRepository,
                        "executedExerciseRepository não pode ser nulo.");
        this.executedSetRepository =
                Objects.requireNonNull(
                        executedSetRepository, "executedSetRepository não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.workoutPlanRepository =
                Objects.requireNonNull(
                        workoutPlanRepository, "workoutPlanRepository não pode ser nulo.");
        this.workoutDayRepository =
                Objects.requireNonNull(
                        workoutDayRepository, "workoutDayRepository não pode ser nulo.");
        this.prescribedExerciseRepository =
                Objects.requireNonNull(
                        prescribedExerciseRepository,
                        "prescribedExerciseRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public WorkoutSessionResponse start(
            AcademyScope scope, UUID actorUserId, StartWorkoutSessionCommand command) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        Objects.requireNonNull(command, "command não pode ser nulo.");

        UUID academyId = scope.academyId();
        Instant now = Instant.now(clock);
        UUID workoutPlanId = null;
        UUID workoutDayId = null;

        if (command.workoutDayId() != null) {
            WorkoutDay dayRef =
                    workoutDayRepository
                            .findByIdAndAcademyId(command.workoutDayId(), academyId)
                            .orElseThrow(
                                    () ->
                                            new ResourceNotFoundException(
                                                    WORKOUT_DAY_NOT_FOUND_MESSAGE));
            // Serializa com edições, arquivamento, exclusão de divisões e snapshots da ficha
            WorkoutPlan plan =
                    workoutPlanRepository
                            .findByIdAndAcademyIdForUpdate(dayRef.getWorkoutPlanId(), academyId)
                            .filter(found -> found.getStudentId().equals(student.getId()))
                            .orElseThrow(
                                    () ->
                                            new ResourceNotFoundException(
                                                    WORKOUT_DAY_NOT_FOUND_MESSAGE));
            WorkoutDay day =
                    workoutDayRepository
                            .findByIdAndWorkoutPlanIdAndAcademyId(
                                    dayRef.getId(), plan.getId(), academyId)
                            .orElseThrow(
                                    () ->
                                            new ResourceNotFoundException(
                                                    WORKOUT_DAY_NOT_FOUND_MESSAGE));
            LocalDate todayUtc = LocalDate.ofInstant(now, ZoneOffset.UTC);
            if (!plan.isEffectiveOn(todayUtc)) {
                throw new BusinessRuleException(
                        "A sessão só pode ser iniciada a partir de uma ficha de treino liberada e"
                                + " vigente.");
            }
            workoutPlanId = plan.getId();
            workoutDayId = day.getId();
        }

        WorkoutSession session =
                WorkoutSession.start(
                        academyId,
                        student.getId(),
                        workoutPlanId,
                        workoutDayId,
                        command.notes(),
                        now);

        if (workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                student.getId(), academyId, WorkoutSessionStatus.IN_PROGRESS)) {
            throw new ConflictException(ACTIVE_SESSION_CONFLICT_MESSAGE);
        }

        WorkoutSession saved =
                UniqueConstraintSupport.executeHandlingUniqueConflict(
                        () -> workoutSessionRepository.saveAndFlush(session),
                        ACTIVE_SESSION_UNIQUE_INDEX,
                        ACTIVE_SESSION_CONFLICT_MESSAGE);
        List<ExecutedExerciseResponse> exerciseResponses =
                workoutDayId == null
                        ? List.of()
                        : snapshotPrescribedExercises(academyId, saved.getId(), workoutDayId, now)
                                .stream()
                                .map(ex -> ExecutedExerciseResponse.from(ex, List.of()))
                                .toList();
        return WorkoutSessionResponse.from(saved, exerciseResponses);
    }

    @Transactional(readOnly = true)
    public Optional<WorkoutSessionResponse> getActive(AcademyScope scope, UUID actorUserId) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        return workoutSessionRepository
                .findInProgressByStudentIdAndAcademyId(student.getId(), scope.academyId())
                .map(
                        session ->
                                ExecutionAccessSupport.toSessionResponse(
                                        session,
                                        scope.academyId(),
                                        executedExerciseRepository,
                                        executedSetRepository));
    }

    @Transactional(readOnly = true)
    public WorkoutSessionResponse getById(AcademyScope scope, UUID actorUserId, UUID sessionId) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        Objects.requireNonNull(sessionId, "sessionId não pode ser nulo.");
        WorkoutSession session =
                workoutSessionRepository
                        .findByIdAndAcademyId(sessionId, scope.academyId())
                        .filter(found -> found.getStudentId().equals(student.getId()))
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                ExecutionAccessSupport.SESSION_NOT_FOUND_MESSAGE));
        return ExecutionAccessSupport.toSessionResponse(
                session, scope.academyId(), executedExerciseRepository, executedSetRepository);
    }

    public WorkoutSessionResponse complete(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            CloseWorkoutSessionCommand command) {
        return closeSession(scope, actorUserId, sessionId, command, false);
    }

    public WorkoutSessionResponse cancel(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            CloseWorkoutSessionCommand command) {
        return closeSession(scope, actorUserId, sessionId, command, true);
    }

    private WorkoutSessionResponse closeSession(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            CloseWorkoutSessionCommand command,
            boolean cancel) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        UUID academyId = scope.academyId();
        WorkoutSession session =
                ExecutionAccessSupport.findOwnedSessionForUpdate(
                        workoutSessionRepository, sessionId, student.getId(), academyId);

        session.ensureMutable();
        Instant now = Instant.now(clock);
        if (now.isBefore(session.getStartedAt())) {
            throw new BusinessRuleException(
                    cancel
                            ? "Instante de cancelamento não pode ser anterior ao início da sessão."
                            : "Instante de conclusão não pode ser anterior ao início da sessão.");
        }
        if (command != null && command.notes() != null) {
            session.updateNotes(command.notes(), now);
        }
        if (cancel) {
            session.cancel(now);
        } else {
            session.complete(now);
        }
        return ExecutionAccessSupport.toSessionResponse(
                workoutSessionRepository.saveAndFlush(session),
                academyId,
                executedExerciseRepository,
                executedSetRepository);
    }

    private List<ExecutedExercise> snapshotPrescribedExercises(
            UUID academyId, UUID sessionId, UUID workoutDayId, Instant now) {
        List<PrescribedExercise> prescribed =
                prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        workoutDayId, academyId);
        if (prescribed.isEmpty()) {
            return List.of();
        }
        List<ExecutedExercise> snapshots = new ArrayList<>(prescribed.size());
        for (int index = 0; index < prescribed.size(); index++) {
            PrescribedExercise item = prescribed.get(index);
            snapshots.add(
                    ExecutedExercise.createFromPrescription(
                            academyId,
                            sessionId,
                            item.getExerciseId(),
                            item.getId(),
                            index + 1,
                            item.getSets(),
                            item.getReps(),
                            item.getSuggestedLoadKg(),
                            item.getRestSeconds(),
                            null,
                            now));
        }
        return executedExerciseRepository.saveAllAndFlush(snapshots);
    }
}

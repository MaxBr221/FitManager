package com.fitmanager.execution;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso para registrar, atualizar e remover Séries Executadas de um Exercício Executado
 * dentro de uma Sessão de Treino em andamento do aluno autenticado (EVO-03, ADR-0001).
 */
@Service
@Transactional
public class ExecutedSetService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final ExecutedExerciseRepository executedExerciseRepository;
    private final ExecutedSetRepository executedSetRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public ExecutedSetService(
            WorkoutSessionRepository workoutSessionRepository,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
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
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public ExecutedSetResponse add(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            UUID executedExerciseId,
            SaveExecutedSetCommand command) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        Objects.requireNonNull(command, "command não pode ser nulo.");

        UUID academyId = scope.academyId();
        WorkoutSession session =
                ExecutionAccessSupport.findOwnedSessionForUpdate(
                        workoutSessionRepository, sessionId, student.getId(), academyId);
        session.ensureMutable();

        ExecutedExercise exercise =
                ExecutionAccessSupport.findExerciseInSession(
                        executedExerciseRepository, executedExerciseId, session.getId(), academyId);
        int nextSetNumber =
                executedSetRepository.findMaxSetNumberByExecutedExerciseIdAndAcademyId(
                                exercise.getId(), academyId)
                        + 1;
        ExecutedSet created =
                ExecutedSet.create(
                        academyId,
                        exercise.getId(),
                        nextSetNumber,
                        command.performedReps(),
                        command.performedLoadKg(),
                        command.completed(),
                        command.notes(),
                        Instant.now(clock));
        return ExecutedSetResponse.from(executedSetRepository.saveAndFlush(created));
    }

    public ExecutedSetResponse update(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            UUID executedExerciseId,
            UUID setId,
            SaveExecutedSetCommand command) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        Objects.requireNonNull(setId, "setId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        UUID academyId = scope.academyId();
        WorkoutSession session =
                ExecutionAccessSupport.findOwnedSessionForUpdate(
                        workoutSessionRepository, sessionId, student.getId(), academyId);
        session.ensureMutable();

        ExecutedExercise exercise =
                ExecutionAccessSupport.findExerciseInSession(
                        executedExerciseRepository, executedExerciseId, session.getId(), academyId);
        ExecutedSet set =
                executedSetRepository
                        .findByIdAndExecutedExerciseIdAndAcademyId(
                                setId, exercise.getId(), academyId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                ExecutionAccessSupport
                                                        .EXECUTED_SET_NOT_FOUND_MESSAGE));
        set.updatePerformance(
                command.performedReps(),
                command.performedLoadKg(),
                command.completed(),
                command.notes(),
                Instant.now(clock));
        return ExecutedSetResponse.from(executedSetRepository.saveAndFlush(set));
    }

    public void delete(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            UUID executedExerciseId,
            UUID setId) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        Objects.requireNonNull(setId, "setId não pode ser nulo.");

        UUID academyId = scope.academyId();
        WorkoutSession session =
                ExecutionAccessSupport.findOwnedSessionForUpdate(
                        workoutSessionRepository, sessionId, student.getId(), academyId);
        session.ensureMutable();

        ExecutedExercise exercise =
                ExecutionAccessSupport.findExerciseInSession(
                        executedExerciseRepository, executedExerciseId, session.getId(), academyId);
        ExecutedSet target =
                executedSetRepository
                        .findByIdAndExecutedExerciseIdAndAcademyId(
                                setId, exercise.getId(), academyId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                ExecutionAccessSupport
                                                        .EXECUTED_SET_NOT_FOUND_MESSAGE));

        executedSetRepository.delete(target);
        executedSetRepository.flush();

        List<ExecutedSet> remaining =
                executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                        exercise.getId(), academyId);
        if (!remaining.isEmpty()) {
            Instant now = Instant.now(clock);
            boolean renumbered = false;
            for (int index = 0; index < remaining.size(); index++) {
                int expected = index + 1;
                ExecutedSet item = remaining.get(index);
                if (item.getSetNumber() != expected) {
                    item.renumber(expected, now);
                    renumbered = true;
                }
            }
            if (renumbered) {
                executedSetRepository.saveAllAndFlush(remaining);
            }
        }
    }
}

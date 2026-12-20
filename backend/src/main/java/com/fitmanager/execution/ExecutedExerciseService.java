package com.fitmanager.execution;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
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
 * Casos de uso para adicionar exercícios avulsos, atualizar status/observações e remover
 * exercícios avulsos de uma Sessão de Treino em andamento do aluno autenticado (EVO-03, ADR-0001).
 */
@Service
@Transactional
public class ExecutedExerciseService {

    private static final String EXERCISE_NOT_FOUND_MESSAGE = "Exercício não encontrado.";

    private final WorkoutSessionRepository workoutSessionRepository;
    private final ExecutedExerciseRepository executedExerciseRepository;
    private final ExecutedSetRepository executedSetRepository;
    private final ExerciseRepository exerciseRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public ExecutedExerciseService(
            WorkoutSessionRepository workoutSessionRepository,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository,
            ExerciseRepository exerciseRepository,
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
        this.exerciseRepository =
                Objects.requireNonNull(
                        exerciseRepository, "exerciseRepository não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public ExecutedExerciseResponse add(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            AddExecutedExerciseCommand command) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Objects.requireNonNull(command.exerciseId(), "exerciseId não pode ser nulo.");

        UUID academyId = scope.academyId();
        WorkoutSession session =
                ExecutionAccessSupport.findOwnedSessionForUpdate(
                        workoutSessionRepository, sessionId, student.getId(), academyId);
        session.ensureMutable();

        Exercise catalogExercise =
                exerciseRepository
                        .findReadableById(command.exerciseId(), academyId)
                        .orElseThrow(() -> new ResourceNotFoundException(EXERCISE_NOT_FOUND_MESSAGE));
        if (!catalogExercise.isActive()) {
            throw new BusinessRuleException(
                    "Não é possível adicionar exercício inativo na sessão de treino.");
        }

        int nextPosition =
                executedExerciseRepository.findMaxPositionByWorkoutSessionIdAndAcademyId(
                                session.getId(), academyId)
                        + 1;
        ExecutedExercise created =
                ExecutedExercise.createUnprescribed(
                        academyId,
                        session.getId(),
                        catalogExercise.getId(),
                        nextPosition,
                        command.notes(),
                        Instant.now(clock));
        return ExecutedExerciseResponse.from(
                executedExerciseRepository.saveAndFlush(created), List.of());
    }

    public ExecutedExerciseResponse update(
            AcademyScope scope,
            UUID actorUserId,
            UUID sessionId,
            UUID executedExerciseId,
            UpdateExecutedExerciseCommand command) {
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
        Instant now = Instant.now(clock);
        // Valida/atualiza notas antes do status para evitar mutação parcial em memória
        if (command.notes() != null) {
            exercise.updateNotes(command.notes(), now);
        }
        if (command.status() != null) {
            switch (command.status()) {
                case PENDING -> exercise.markPending(now);
                case COMPLETED -> exercise.markCompleted(now);
                case SKIPPED -> exercise.markSkipped(now);
            }
        }
        ExecutedExercise saved = executedExerciseRepository.saveAndFlush(exercise);
        List<ExecutedSet> sets =
                executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                        saved.getId(), academyId);
        return ExecutedExerciseResponse.from(saved, sets);
    }

    public void delete(
            AcademyScope scope, UUID actorUserId, UUID sessionId, UUID executedExerciseId) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);

        UUID academyId = scope.academyId();
        WorkoutSession session =
                ExecutionAccessSupport.findOwnedSessionForUpdate(
                        workoutSessionRepository, sessionId, student.getId(), academyId);
        session.ensureMutable();

        ExecutedExercise target =
                ExecutionAccessSupport.findExerciseInSession(
                        executedExerciseRepository, executedExerciseId, session.getId(), academyId);
        if (target.isFromPrescription()) {
            throw new BusinessRuleException(
                    "Exercícios originados de prescrição não podem ser removidos da sessão;"
                            + " marque-os como pulados (SKIPPED).");
        }

        executedSetRepository.deleteAllByExecutedExerciseIdAndAcademyId(target.getId(), academyId);
        executedSetRepository.flush();
        executedExerciseRepository.delete(target);
        executedExerciseRepository.flush();

        List<ExecutedExercise> remaining =
                executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        session.getId(), academyId);
        if (!remaining.isEmpty()) {
            Instant now = Instant.now(clock);
            boolean reordered = false;
            for (int index = 0; index < remaining.size(); index++) {
                int expected = index + 1;
                ExecutedExercise item = remaining.get(index);
                if (item.getPosition() != expected) {
                    item.moveToPosition(expected, now);
                    reordered = true;
                }
            }
            if (reordered) {
                executedExerciseRepository.saveAllAndFlush(remaining);
            }
        }
    }
}

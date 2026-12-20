package com.fitmanager.execution;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Regras compartilhadas de autenticação/elegibilidade ativa do aluno, bloqueio da sessão raiz e
 * montagem em lote de respostas da execução de treino (ADR-0001).
 */
final class ExecutionAccessSupport {

    static final String STUDENT_NOT_FOUND_MESSAGE = "Aluno não encontrado.";
    static final String SESSION_NOT_FOUND_MESSAGE = "Sessão de treino não encontrada.";
    static final String EXECUTED_EXERCISE_NOT_FOUND_MESSAGE =
            "Exercício executado não encontrado.";
    static final String EXECUTED_SET_NOT_FOUND_MESSAGE = "Série executada não encontrada.";

    private ExecutionAccessSupport() {}

    static void requireProfessionalScope(AcademyScope scope) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem consultar o histórico de"
                            + " alunos.");
        }
    }

    static Student resolveAuthenticatedStudent(
            AcademyScope scope,
            UUID actorUserId,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository) {
        if (scope == null || !scope.hasRole(MembershipRole.STUDENT)) {
            throw new ForbiddenException(
                    "Apenas alunos ativos da academia podem gerenciar sessões de treino.");
        }
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        UUID academyId = scope.academyId();
        Student student =
                studentRepository
                        .findByUserIdAndAcademyId(actorUserId, academyId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
        UserAcademyMembership membership =
                membershipRepository
                        .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                                student.getMembershipId(), academyId, MembershipRole.STUDENT)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
        if (!membership.isActive()) {
            throw new BusinessRuleException(
                    "Vínculo de aluno inativo não permite gerenciar sessões de treino.");
        }
        if (membership.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Usuário inativo não permite gerenciar sessões de treino.");
        }
        if (!membership.getAcademy().isActive()) {
            throw new BusinessRuleException(
                    "Academia inativa não permite gerenciar sessões de treino.");
        }
        return student;
    }

    static WorkoutSession findOwnedSessionForUpdate(
            WorkoutSessionRepository repository,
            UUID sessionId,
            UUID studentId,
            UUID academyId) {
        Objects.requireNonNull(sessionId, "sessionId não pode ser nulo.");
        return repository
                .findByIdAndAcademyIdForUpdate(sessionId, academyId)
                .filter(found -> found.getStudentId().equals(studentId))
                .orElseThrow(() -> new ResourceNotFoundException(SESSION_NOT_FOUND_MESSAGE));
    }

    static ExecutedExercise findExerciseInSession(
            ExecutedExerciseRepository repository,
            UUID executedExerciseId,
            UUID sessionId,
            UUID academyId) {
        Objects.requireNonNull(executedExerciseId, "executedExerciseId não pode ser nulo.");
        return repository
                .findByIdAndWorkoutSessionIdAndAcademyId(
                        executedExerciseId, sessionId, academyId)
                .orElseThrow(
                        () -> new ResourceNotFoundException(EXECUTED_EXERCISE_NOT_FOUND_MESSAGE));
    }

    static WorkoutSessionResponse toSessionResponse(
            WorkoutSession session,
            UUID academyId,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository) {
        List<ExecutedExercise> exercises =
                executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        session.getId(), academyId);
        if (exercises.isEmpty()) {
            return WorkoutSessionResponse.from(session, List.of());
        }
        List<UUID> exerciseIds = exercises.stream().map(ExecutedExercise::getId).toList();
        Map<UUID, List<ExecutedSet>> setsByExerciseId =
                executedSetRepository
                        .findAllByExecutedExerciseIdInAndAcademyId(exerciseIds, academyId)
                        .stream()
                        .collect(Collectors.groupingBy(ExecutedSet::getExecutedExerciseId));
        List<ExecutedExerciseResponse> exerciseResponses =
                exercises.stream()
                        .map(
                                ex ->
                                        ExecutedExerciseResponse.from(
                                                ex, setsByExerciseId.getOrDefault(ex.getId(), List.of())))
                        .toList();
        return WorkoutSessionResponse.from(session, exerciseResponses);
    }
}

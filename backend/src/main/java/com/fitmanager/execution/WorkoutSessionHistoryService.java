package com.fitmanager.execution;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas paginadas de histórico e detalhe de Sessões de Treino para o próprio aluno e para
 * profissionais ativos da mesma academia, inclusive alunos desativados (EVO-05, ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class WorkoutSessionHistoryService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final ExecutedExerciseRepository executedExerciseRepository;
    private final ExecutedSetRepository executedSetRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;

    public WorkoutSessionHistoryService(
            WorkoutSessionRepository workoutSessionRepository,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository) {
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
    }

    public WorkoutSessionHistoryPageResponse listOwn(
            AcademyScope scope, UUID actorUserId, WorkoutSessionHistoryQuery query) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        return listForStudent(scope.academyId(), student.getId(), query);
    }

    public WorkoutSessionHistoryPageResponse listByStudent(
            AcademyScope scope, UUID studentId, WorkoutSessionHistoryQuery query) {
        ExecutionAccessSupport.requireProfessionalScope(scope);
        Student student = findStudentInAcademy(studentId, scope.academyId());
        return listForStudent(scope.academyId(), student.getId(), query);
    }

    public WorkoutSessionResponse getByStudentAndId(
            AcademyScope scope, UUID studentId, UUID sessionId) {
        ExecutionAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(sessionId, "sessionId não pode ser nulo.");
        UUID academyId = scope.academyId();
        Student student = findStudentInAcademy(studentId, academyId);
        WorkoutSession session =
                workoutSessionRepository
                        .findByIdAndAcademyId(sessionId, academyId)
                        .filter(found -> found.getStudentId().equals(student.getId()))
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                ExecutionAccessSupport.SESSION_NOT_FOUND_MESSAGE));
        return ExecutionAccessSupport.toSessionResponse(
                session, academyId, executedExerciseRepository, executedSetRepository);
    }

    private WorkoutSessionHistoryPageResponse listForStudent(
            UUID academyId, UUID studentId, WorkoutSessionHistoryQuery query) {
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Page<WorkoutSession> pageResult =
                workoutSessionRepository.searchHistory(academyId, studentId, query);
        List<WorkoutSession> sessions = pageResult.getContent();
        if (sessions.isEmpty()) {
            return WorkoutSessionHistoryPageResponse.from(pageResult, List.of());
        }

        List<UUID> sessionIds = sessions.stream().map(WorkoutSession::getId).toList();
        List<ExecutedExercise> exercises =
                executedExerciseRepository.findAllByWorkoutSessionIdInAndAcademyId(
                        sessionIds, academyId);
        Map<UUID, List<ExecutedExercise>> exercisesBySessionId =
                exercises.stream()
                        .collect(Collectors.groupingBy(ExecutedExercise::getWorkoutSessionId));

        Map<UUID, List<ExecutedSet>> setsByExerciseId;
        if (exercises.isEmpty()) {
            setsByExerciseId = Map.of();
        } else {
            List<UUID> exerciseIds = exercises.stream().map(ExecutedExercise::getId).toList();
            setsByExerciseId =
                    executedSetRepository
                            .findAllByExecutedExerciseIdInAndAcademyId(exerciseIds, academyId)
                            .stream()
                            .collect(Collectors.groupingBy(ExecutedSet::getExecutedExerciseId));
        }

        List<WorkoutSessionHistoryItemResponse> items =
                sessions.stream()
                        .map(
                                session -> {
                                    List<ExecutedExerciseResponse> exerciseResponses =
                                            exercisesBySessionId
                                                    .getOrDefault(session.getId(), List.of())
                                                    .stream()
                                                    .map(
                                                            ex ->
                                                                    ExecutedExerciseResponse.from(
                                                                            ex,
                                                                            setsByExerciseId
                                                                                    .getOrDefault(
                                                                                            ex
                                                                                                    .getId(),
                                                                                            List
                                                                                                    .of())))
                                                    .toList();
                                    return WorkoutSessionHistoryItemResponse.from(
                                            session,
                                            WorkoutSessionSummaryResponse.from(exerciseResponses));
                                })
                        .toList();
        return WorkoutSessionHistoryPageResponse.from(pageResult, items);
    }

    private Student findStudentInAcademy(UUID studentId, UUID academyId) {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        return studentRepository
                .findByIdAndAcademyId(studentId, academyId)
                .orElseThrow(
                        () ->
                                new ResourceNotFoundException(
                                        ExecutionAccessSupport.STUDENT_NOT_FOUND_MESSAGE));
    }
}

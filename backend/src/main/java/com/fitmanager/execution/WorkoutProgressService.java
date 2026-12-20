package com.fitmanager.execution;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas analíticas determinísticas de frequência e evolução de cargas sobre registros reais
 * concluídos para o próprio aluno e para profissionais ativos da mesma academia, inclusive alunos
 * desativados (EVO-06, ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class WorkoutProgressService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final ExecutedExerciseRepository executedExerciseRepository;
    private final ExecutedSetRepository executedSetRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public WorkoutProgressService(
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

    public WorkoutFrequencyResponse getOwnFrequency(
            AcademyScope scope, UUID actorUserId, Instant from, Instant to) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        return calculateFrequencyForStudent(scope.academyId(), student.getId(), from, to);
    }

    public WorkoutFrequencyResponse getStudentFrequency(
            AcademyScope scope, UUID studentId, Instant from, Instant to) {
        ExecutionAccessSupport.requireProfessionalScope(scope);
        Student student = findStudentInAcademy(studentId, scope.academyId());
        return calculateFrequencyForStudent(scope.academyId(), student.getId(), from, to);
    }

    public ExerciseProgressionResponse getOwnExerciseProgression(
            AcademyScope scope, UUID actorUserId, UUID exerciseId, Instant from, Instant to) {
        Student student =
                ExecutionAccessSupport.resolveAuthenticatedStudent(
                        scope, actorUserId, studentRepository, membershipRepository);
        return calculateProgressionForStudent(
                scope.academyId(), student.getId(), exerciseId, from, to);
    }

    public ExerciseProgressionResponse getStudentExerciseProgression(
            AcademyScope scope, UUID studentId, UUID exerciseId, Instant from, Instant to) {
        ExecutionAccessSupport.requireProfessionalScope(scope);
        Student student = findStudentInAcademy(studentId, scope.academyId());
        return calculateProgressionForStudent(
                scope.academyId(), student.getId(), exerciseId, from, to);
    }

    private WorkoutFrequencyResponse calculateFrequencyForStudent(
            UUID academyId, UUID studentId, Instant from, Instant to) {
        WorkoutProgressQuery query = WorkoutProgressQuery.resolve(from, to, clock);
        List<WorkoutSession> completedSessions =
                workoutSessionRepository.findCompletedInRangeByStudentIdAndAcademyId(
                        academyId, studentId, query.from(), query.to());
        return WorkoutProgressCalculator.calculateFrequency(query, completedSessions);
    }

    private ExerciseProgressionResponse calculateProgressionForStudent(
            UUID academyId, UUID studentId, UUID exerciseId, Instant from, Instant to) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        WorkoutProgressQuery query = WorkoutProgressQuery.resolve(from, to, clock);
        List<WorkoutSessionExerciseProjection> projections =
                executedExerciseRepository.findCompletedSessionExercisesByExerciseInRange(
                        academyId, studentId, exerciseId, query.from(), query.to());
        if (projections.isEmpty()) {
            return WorkoutProgressCalculator.calculateProgression(
                    exerciseId, query, List.of(), Map.of());
        }

        List<UUID> exerciseIds =
                projections.stream()
                        .map(WorkoutSessionExerciseProjection::executedExerciseId)
                        .toList();
        Map<UUID, List<ExecutedSet>> completedSetsByExerciseId =
                executedSetRepository
                        .findAllCompletedByExecutedExerciseIdInAndAcademyId(exerciseIds, academyId)
                        .stream()
                        .collect(Collectors.groupingBy(ExecutedSet::getExecutedExerciseId));
        return WorkoutProgressCalculator.calculateProgression(
                exerciseId, query, projections, completedSetsByExerciseId);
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

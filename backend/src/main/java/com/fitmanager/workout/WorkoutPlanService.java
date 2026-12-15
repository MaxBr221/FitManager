package com.fitmanager.workout;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de criação em rascunho, edição de metadados, liberação atômica e leitura de Fichas
 * de Treino vinculadas a alunos no respectivo {@link AcademyScope} (Recurso Privado de Academia,
 * ADR-0001).
 */
@Service
@Transactional
public class WorkoutPlanService {

    private final WorkoutPlanRepository workoutPlanRepository;
    private final WorkoutDayRepository workoutDayRepository;
    private final PrescribedExerciseRepository prescribedExerciseRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public WorkoutPlanService(
            WorkoutPlanRepository workoutPlanRepository,
            WorkoutDayRepository workoutDayRepository,
            PrescribedExerciseRepository prescribedExerciseRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            Clock clock) {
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
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public WorkoutPlanResponse create(
            AcademyScope scope,
            UUID actorUserId,
            UUID studentId,
            SaveWorkoutPlanCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutAccessSupport.validateEligibleStudentMembership(
                studentRepository,
                membershipRepository,
                scope.academyId(),
                studentId,
                WorkoutAccessSupport.StudentPlanAction.CREATE);

        WorkoutPlan workoutPlan =
                WorkoutPlan.createDraft(
                        scope.academyId(),
                        studentId,
                        actorUserId,
                        null,
                        command.title(),
                        command.goal(),
                        command.notes(),
                        command.startsOn(),
                        command.endsOn(),
                        Instant.now(clock));

        return WorkoutPlanResponse.from(workoutPlanRepository.saveAndFlush(workoutPlan));
    }

    public WorkoutPlanResponse update(
            AcademyScope scope, UUID workoutPlanId, SaveWorkoutPlanCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutPlan workoutPlan =
                WorkoutAccessSupport.findPlanInAcademy(
                        workoutPlanRepository, workoutPlanId, scope.academyId());
        WorkoutAccessSupport.requireEditablePlanAndStudent(
                workoutPlan, studentRepository, membershipRepository, scope.academyId());

        workoutPlan.updateDetails(
                command.title(),
                command.goal(),
                command.notes(),
                command.startsOn(),
                command.endsOn(),
                Instant.now(clock));
        return WorkoutPlanResponse.from(workoutPlanRepository.saveAndFlush(workoutPlan));
    }

    public WorkoutPlanResponse release(AcademyScope scope, UUID workoutPlanId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");

        UUID studentId =
                workoutPlanRepository
                        .findStudentIdByIdAndAcademyId(workoutPlanId, scope.academyId())
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                WorkoutAccessSupport
                                                        .WORKOUT_PLAN_NOT_FOUND_MESSAGE));
        WorkoutAccessSupport.lockAndValidateEligibleStudentMembership(
                studentRepository,
                membershipRepository,
                scope.academyId(),
                studentId,
                WorkoutAccessSupport.StudentPlanAction.RELEASE);

        WorkoutPlan targetPlan =
                WorkoutAccessSupport.findPlanInAcademyForUpdate(
                        workoutPlanRepository, workoutPlanId, scope.academyId());
        Instant now = Instant.now(clock);
        LocalDate todayUtc = LocalDate.ofInstant(now, ZoneOffset.UTC);
        targetPlan.ensureReleasableOn(todayUtc);

        List<WorkoutDay> days =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        targetPlan.getId(), scope.academyId());
        if (days.isEmpty()) {
            throw new BusinessRuleException(
                    "Ficha de treino deve possuir ao menos uma divisão de treino para ser"
                            + " liberada.");
        }
        List<UUID> dayIds = days.stream().map(WorkoutDay::getId).toList();
        Set<UUID> populatedDayIds =
                prescribedExerciseRepository
                        .findAllByWorkoutDayIdInAndAcademyId(dayIds, scope.academyId())
                        .stream()
                        .map(PrescribedExercise::getWorkoutDayId)
                        .collect(Collectors.toSet());
        if (populatedDayIds.size() < days.size()) {
            throw new BusinessRuleException(
                    "Todas as divisões da ficha de treino devem possuir ao menos um exercício"
                            + " prescrito para serem liberadas.");
        }

        workoutPlanRepository
                .findReleasedByStudentIdAndAcademyId(targetPlan.getStudentId(), scope.academyId())
                .filter(previous -> !previous.getId().equals(targetPlan.getId()))
                .ifPresent(
                        previous -> {
                            previous.archive(now);
                            workoutPlanRepository.saveAndFlush(previous);
                        });

        targetPlan.release(now);
        return WorkoutPlanResponse.from(workoutPlanRepository.saveAndFlush(targetPlan));
    }

    @Transactional(readOnly = true)
    public WorkoutPlanResponse getById(AcademyScope scope, UUID workoutPlanId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        return WorkoutPlanResponse.from(
                WorkoutAccessSupport.findPlanInAcademy(
                        workoutPlanRepository, workoutPlanId, scope.academyId()));
    }

    @Transactional(readOnly = true)
    public List<WorkoutPlanResponse> listByStudent(AcademyScope scope, UUID studentId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Student student =
                WorkoutAccessSupport.findStudentInAcademy(
                        studentRepository, studentId, scope.academyId());
        return workoutPlanRepository
                .findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                        student.getId(), scope.academyId())
                .stream()
                .map(WorkoutPlanResponse::from)
                .toList();
    }
}

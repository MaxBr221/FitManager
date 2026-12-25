package com.fitmanager.workout;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.notification.NotificationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de criação em rascunho, edição de metadados, liberação atômica, arquivamento
 * preservando histórico, duplicação profunda com linhagem, validação de ficha atual e consulta
 * filtrada de Fichas de Treino vinculadas a alunos no respectivo {@link AcademyScope} (Recurso
 * Privado de Academia, ADR-0001).
 */
@Service
@Transactional
public class WorkoutPlanService {

    private final WorkoutPlanRepository workoutPlanRepository;
    private final WorkoutDayRepository workoutDayRepository;
    private final PrescribedExerciseRepository prescribedExerciseRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final NotificationService notificationService;
    private final AdministrativeAuditService auditService;
    private final Clock clock;

    public WorkoutPlanService(
            WorkoutPlanRepository workoutPlanRepository,
            WorkoutDayRepository workoutDayRepository,
            PrescribedExerciseRepository prescribedExerciseRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            NotificationService notificationService,
            AdministrativeAuditService auditService,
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
        this.notificationService =
                Objects.requireNonNull(
                        notificationService, "notificationService não pode ser nulo.");
        this.auditService = Objects.requireNonNull(auditService, "auditService não pode ser nulo.");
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

        WorkoutPlan saved = workoutPlanRepository.saveAndFlush(workoutPlan);
        auditService.recordWorkoutPlanAction(
                actorUserId,
                scope.academyId(),
                saved.getId(),
                AdministrativeAction.WORKOUT_PLAN_CREATED);
        return WorkoutPlanResponse.from(saved);
    }

    public WorkoutPlanResponse update(
            AcademyScope scope,
            UUID actorUserId,
            UUID workoutPlanId,
            SaveWorkoutPlanCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutPlan workoutPlan =
                WorkoutAccessSupport.findPlanInAcademy(
                        workoutPlanRepository, workoutPlanId, scope.academyId());
        Student student =
                WorkoutAccessSupport.requireEditablePlanAndStudent(
                        workoutPlan, studentRepository, membershipRepository, scope.academyId());

        Instant now = Instant.now(clock);
        workoutPlan.updateDetails(
                command.title(),
                command.goal(),
                command.notes(),
                command.startsOn(),
                command.endsOn(),
                now);
        WorkoutPlan saved = workoutPlanRepository.saveAndFlush(workoutPlan);
        if (saved.isReleased()) {
            notificationService.notifyWorkoutPlanUpdated(
                    scope.academyId(),
                    student.getUserId(),
                    saved.getId(),
                    saved.getTitle(),
                    now);
        }
        auditService.recordWorkoutPlanAction(
                actorUserId,
                scope.academyId(),
                saved.getId(),
                AdministrativeAction.WORKOUT_PLAN_UPDATED);
        return WorkoutPlanResponse.from(saved);
    }

    public WorkoutPlanResponse release(AcademyScope scope, UUID actorUserId, UUID workoutPlanId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");

        UUID studentId = findStudentIdInAcademy(scope.academyId(), workoutPlanId);
        Student student =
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
                            auditService.recordWorkoutPlanAction(
                                    actorUserId,
                                    scope.academyId(),
                                    previous.getId(),
                                    AdministrativeAction.WORKOUT_PLAN_ARCHIVED);
                        });

        targetPlan.release(now);
        WorkoutPlan savedPlan = workoutPlanRepository.saveAndFlush(targetPlan);
        notificationService.notifyWorkoutPlanReleased(
                scope.academyId(),
                student.getUserId(),
                savedPlan.getId(),
                savedPlan.getTitle(),
                now);
        auditService.recordWorkoutPlanAction(
                actorUserId,
                scope.academyId(),
                savedPlan.getId(),
                AdministrativeAction.WORKOUT_PLAN_RELEASED);
        return WorkoutPlanResponse.from(savedPlan);
    }

    public WorkoutPlanResponse archive(AcademyScope scope, UUID actorUserId, UUID workoutPlanId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");

        UUID studentId = findStudentIdInAcademy(scope.academyId(), workoutPlanId);
        WorkoutAccessSupport.lockAndValidateActiveAcademyForStudent(
                studentRepository,
                membershipRepository,
                scope.academyId(),
                studentId,
                WorkoutAccessSupport.StudentPlanAction.ARCHIVE);

        WorkoutPlan targetPlan =
                WorkoutAccessSupport.findPlanInAcademyForUpdate(
                        workoutPlanRepository, workoutPlanId, scope.academyId());
        if (targetPlan.isArchived()) {
            return WorkoutPlanResponse.from(targetPlan);
        }

        targetPlan.archive(Instant.now(clock));
        WorkoutPlan saved = workoutPlanRepository.saveAndFlush(targetPlan);
        auditService.recordWorkoutPlanAction(
                actorUserId,
                scope.academyId(),
                saved.getId(),
                AdministrativeAction.WORKOUT_PLAN_ARCHIVED);
        return WorkoutPlanResponse.from(saved);
    }

    public WorkoutPlanResponse duplicate(
            AcademyScope scope,
            UUID actorUserId,
            UUID sourceWorkoutPlanId,
            DuplicateWorkoutPlanCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(sourceWorkoutPlanId, "sourceWorkoutPlanId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        UUID sourceStudentId = findStudentIdInAcademy(scope.academyId(), sourceWorkoutPlanId);
        UUID targetStudentId =
                command.targetStudentId() != null ? command.targetStudentId() : sourceStudentId;

        WorkoutAccessSupport.lockAndValidateEligibleStudentMembership(
                studentRepository,
                membershipRepository,
                scope.academyId(),
                targetStudentId,
                WorkoutAccessSupport.StudentPlanAction.DUPLICATE);

        WorkoutPlan sourcePlan =
                WorkoutAccessSupport.findPlanInAcademyForUpdate(
                        workoutPlanRepository, sourceWorkoutPlanId, scope.academyId());

        Instant now = Instant.now(clock);
        WorkoutPlan duplicatedPlan =
                WorkoutPlan.createDraft(
                        scope.academyId(),
                        targetStudentId,
                        actorUserId,
                        sourcePlan.getId(),
                        command.title() != null ? command.title() : sourcePlan.getTitle(),
                        command.goal() != null ? command.goal() : sourcePlan.getGoal(),
                        command.notes() != null ? command.notes() : sourcePlan.getNotes(),
                        command.startsOn(),
                        command.endsOn(),
                        now);
        WorkoutPlan savedPlan = workoutPlanRepository.saveAndFlush(duplicatedPlan);
        copyDaysAndPrescribedExercises(
                scope.academyId(), sourcePlan.getId(), savedPlan.getId(), now);
        auditService.recordWorkoutPlanAction(
                actorUserId,
                scope.academyId(),
                savedPlan.getId(),
                AdministrativeAction.WORKOUT_PLAN_DUPLICATED);
        return WorkoutPlanResponse.from(savedPlan);
    }

    @Transactional(readOnly = true)
    public Optional<WorkoutPlanResponse> getOwnCurrentWorkoutPlan(
            AcademyScope scope, UUID actorUserId) {
        WorkoutAccessSupport.requireStudentScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Student student =
                WorkoutAccessSupport.validateOwnStudentEligibility(
                        studentRepository, membershipRepository, scope.academyId(), actorUserId);
        return findCurrentPlanResponse(student.getId(), scope.academyId());
    }

    @Transactional(readOnly = true)
    public Optional<List<StudentWorkoutDayResponse>> getOwnCurrentWorkoutPlanDays(
            AcademyScope scope, UUID actorUserId) {
        WorkoutAccessSupport.requireStudentScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Student student =
                WorkoutAccessSupport.validateOwnStudentEligibility(
                        studentRepository, membershipRepository, scope.academyId(), actorUserId);
        Optional<WorkoutPlan> currentPlan =
                findCurrentReleasedPlan(student.getId(), scope.academyId());
        if (currentPlan.isEmpty()) {
            return Optional.empty();
        }

        List<WorkoutDay> days =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        currentPlan.get().getId(), scope.academyId());
        if (days.isEmpty()) {
            return Optional.of(List.of());
        }

        List<UUID> dayIds = days.stream().map(WorkoutDay::getId).toList();
        Map<UUID, Integer> exerciseCounts =
                prescribedExerciseRepository.countByWorkoutDayIdsAndAcademyId(
                        dayIds, scope.academyId());
        return Optional.of(
                days.stream()
                        .map(
                                day ->
                                        StudentWorkoutDayResponse.from(
                                                day, exerciseCounts.getOrDefault(day.getId(), 0)))
                        .toList());
    }

    @Transactional(readOnly = true)
    public Optional<WorkoutPlanResponse> getCurrentByStudent(AcademyScope scope, UUID studentId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Student student =
                WorkoutAccessSupport.findStudentInAcademy(
                        studentRepository, studentId, scope.academyId());
        return findCurrentPlanResponse(student.getId(), scope.academyId());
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
        return listByStudent(scope, studentId, null);
    }

    @Transactional(readOnly = true)
    public List<WorkoutPlanResponse> listByStudent(
            AcademyScope scope, UUID studentId, WorkoutPlanStatus status) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Student student =
                WorkoutAccessSupport.findStudentInAcademy(
                        studentRepository, studentId, scope.academyId());
        List<WorkoutPlan> plans;
        if (status == null) {
            plans =
                    workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                            student.getId(), scope.academyId());
        } else if (status == WorkoutPlanStatus.ARCHIVED) {
            plans =
                    workoutPlanRepository
                            .findAllByStudentIdAndAcademyIdAndStatusOrderByArchivedAtDescIdDesc(
                                    student.getId(), scope.academyId(), WorkoutPlanStatus.ARCHIVED);
        } else {
            plans =
                    workoutPlanRepository
                            .findAllByStudentIdAndAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
                                    student.getId(), scope.academyId(), status);
        }
        return plans.stream().map(WorkoutPlanResponse::from).toList();
    }

    private void copyDaysAndPrescribedExercises(
            UUID academyId, UUID sourcePlanId, UUID targetPlanId, Instant now) {
        List<WorkoutDay> sourceDays =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(sourcePlanId, academyId);
        if (sourceDays.isEmpty()) {
            return;
        }

        List<WorkoutDay> copiedDays = new ArrayList<>(sourceDays.size());
        List<UUID> sourceDayIds = new ArrayList<>(sourceDays.size());
        Map<UUID, UUID> targetDayIdBySourceDayId = new HashMap<>(sourceDays.size() * 2);
        for (int index = 0; index < sourceDays.size(); index++) {
            WorkoutDay sourceDay = sourceDays.get(index);
            WorkoutDay copiedDay =
                    WorkoutDay.create(
                            academyId,
                            targetPlanId,
                            sourceDay.getDivisionCode(),
                            sourceDay.getTitle(),
                            index + 1,
                            sourceDay.getNotes(),
                            now);
            copiedDays.add(copiedDay);
            sourceDayIds.add(sourceDay.getId());
            targetDayIdBySourceDayId.put(sourceDay.getId(), copiedDay.getId());
        }
        workoutDayRepository.saveAllAndFlush(copiedDays);

        List<PrescribedExercise> sourceExercises =
                prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        sourceDayIds, academyId);
        if (sourceExercises.isEmpty()) {
            return;
        }

        Map<UUID, Integer> positionByTargetDayId = new HashMap<>(copiedDays.size() * 2);
        List<PrescribedExercise> copiedExercises = new ArrayList<>(sourceExercises.size());
        for (PrescribedExercise sourceExercise : sourceExercises) {
            UUID targetDayId = targetDayIdBySourceDayId.get(sourceExercise.getWorkoutDayId());
            if (targetDayId == null) {
                throw new IllegalStateException(
                        "Divisão de origem ausente ao duplicar exercício prescrito: "
                                + sourceExercise.getWorkoutDayId());
            }
            int nextPosition = positionByTargetDayId.getOrDefault(targetDayId, 0) + 1;
            positionByTargetDayId.put(targetDayId, nextPosition);
            copiedExercises.add(
                    PrescribedExercise.create(
                            academyId,
                            targetDayId,
                            sourceExercise.getExerciseId(),
                            nextPosition,
                            sourceExercise.getSets(),
                            sourceExercise.getReps(),
                            sourceExercise.getSuggestedLoadKg(),
                            sourceExercise.getRestSeconds(),
                            sourceExercise.getNotes(),
                            now));
        }
        prescribedExerciseRepository.saveAllAndFlush(copiedExercises);
    }

    private Optional<WorkoutPlan> findCurrentReleasedPlan(UUID studentId, UUID academyId) {
        LocalDate todayUtc = LocalDate.ofInstant(Instant.now(clock), ZoneOffset.UTC);
        return workoutPlanRepository
                .findReleasedByStudentIdAndAcademyId(studentId, academyId)
                .filter(plan -> plan.isEffectiveOn(todayUtc));
    }

    private Optional<WorkoutPlanResponse> findCurrentPlanResponse(UUID studentId, UUID academyId) {
        return findCurrentReleasedPlan(studentId, academyId).map(WorkoutPlanResponse::from);
    }

    private UUID findStudentIdInAcademy(UUID academyId, UUID workoutPlanId) {
        return workoutPlanRepository
                .findStudentIdByIdAndAcademyId(workoutPlanId, academyId)
                .orElseThrow(
                        () ->
                                new ResourceNotFoundException(
                                        WorkoutAccessSupport.WORKOUT_PLAN_NOT_FOUND_MESSAGE));
    }
}

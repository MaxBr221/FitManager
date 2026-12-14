package com.fitmanager.workout;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de criação, edição, listagem, reordenação e remoção de Divisões de Treino em uma
 * Ficha de Treino no respectivo {@link AcademyScope} (TRE-04, ADR-0001).
 */
@Service
@Transactional
public class WorkoutDayService {

    private final WorkoutPlanRepository workoutPlanRepository;
    private final WorkoutDayRepository workoutDayRepository;
    private final PrescribedExerciseRepository prescribedExerciseRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public WorkoutDayService(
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

    @Transactional(readOnly = true)
    public List<WorkoutDayResponse> list(AcademyScope scope, UUID workoutPlanId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        WorkoutPlan workoutPlan =
                WorkoutAccessSupport.findPlanInAcademy(
                        workoutPlanRepository, workoutPlanId, scope.academyId());
        return workoutDayRepository
                .findAllByWorkoutPlanIdAndAcademyId(workoutPlan.getId(), scope.academyId())
                .stream()
                .map(WorkoutDayResponse::from)
                .toList();
    }

    public WorkoutDayResponse create(
            AcademyScope scope, UUID workoutPlanId, SaveWorkoutDayCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutPlan workoutPlan = findEditablePlanLocked(scope.academyId(), workoutPlanId);
        List<WorkoutDay> existingDays =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        workoutPlan.getId(), scope.academyId());
        int nextPosition =
                existingDays.stream().mapToInt(WorkoutDay::getPosition).max().orElse(0) + 1;

        WorkoutDay created =
                WorkoutDay.create(
                        scope.academyId(),
                        workoutPlan.getId(),
                        command.divisionCode(),
                        command.title(),
                        nextPosition,
                        command.notes(),
                        Instant.now(clock));
        return WorkoutDayResponse.from(workoutDayRepository.saveAndFlush(created));
    }

    public WorkoutDayResponse update(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            SaveWorkoutDayCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutPlan workoutPlan = findEditablePlanLocked(scope.academyId(), workoutPlanId);
        WorkoutDay workoutDay =
                WorkoutAccessSupport.findDayInPlan(
                        workoutDayRepository, workoutDayId, workoutPlan.getId(), scope.academyId());

        workoutDay.updateDetails(
                command.divisionCode(), command.title(), command.notes(), Instant.now(clock));
        return WorkoutDayResponse.from(workoutDayRepository.saveAndFlush(workoutDay));
    }

    public List<WorkoutDayResponse> reorder(
            AcademyScope scope, UUID workoutPlanId, ReorderWorkoutDaysCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutPlan workoutPlan = findEditablePlanLocked(scope.academyId(), workoutPlanId);
        List<UUID> dayIds = command.dayIds();
        if (dayIds == null || dayIds.isEmpty() || dayIds.stream().anyMatch(Objects::isNull)) {
            throw new BusinessRuleException(
                    "Lista de divisões para reordenação é obrigatória e não pode conter itens"
                            + " nulos.");
        }
        Set<UUID> uniqueIds = new LinkedHashSet<>(dayIds);
        if (uniqueIds.size() != dayIds.size()) {
            throw new BusinessRuleException(
                    "Lista de divisões para reordenação contém identificadores duplicados.");
        }

        List<WorkoutDay> existingDays =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        workoutPlan.getId(), scope.academyId());
        Map<UUID, WorkoutDay> existingById =
                existingDays.stream()
                        .collect(Collectors.toMap(WorkoutDay::getId, Function.identity()));
        if (uniqueIds.size() != existingById.size() || !existingById.keySet().containsAll(uniqueIds)) {
            throw new BusinessRuleException(
                    "Reordenação deve conter exatamente todas as divisões da ficha de treino.");
        }

        List<WorkoutDay> orderedDays = dayIds.stream().map(existingById::get).toList();
        resequenceIfNeeded(orderedDays, Instant.now(clock));
        return orderedDays.stream().map(WorkoutDayResponse::from).toList();
    }

    public void delete(AcademyScope scope, UUID workoutPlanId, UUID workoutDayId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");

        WorkoutPlan workoutPlan = findEditablePlanLocked(scope.academyId(), workoutPlanId);
        WorkoutDay workoutDay =
                WorkoutAccessSupport.findDayInPlan(
                        workoutDayRepository, workoutDayId, workoutPlan.getId(), scope.academyId());

        if (prescribedExerciseRepository.existsByWorkoutDayIdAndAcademyId(
                workoutDay.getId(), scope.academyId())) {
            throw new BusinessRuleException(
                    "Divisão de treino possui exercícios prescritos vinculados e não pode ser"
                            + " removida.");
        }

        workoutDayRepository.delete(workoutDay);
        workoutDayRepository.flush();

        List<WorkoutDay> remaining =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                        workoutPlan.getId(), scope.academyId());
        resequenceIfNeeded(remaining, Instant.now(clock));
    }

    private WorkoutPlan findEditablePlanLocked(UUID academyId, UUID workoutPlanId) {
        return WorkoutAccessSupport.findEditablePlanForUpdate(
                workoutPlanRepository,
                studentRepository,
                membershipRepository,
                workoutPlanId,
                academyId);
    }

    private void resequenceIfNeeded(List<WorkoutDay> orderedDays, Instant now) {
        List<WorkoutDay> changed = new ArrayList<>();
        for (int index = 0; index < orderedDays.size(); index++) {
            WorkoutDay day = orderedDays.get(index);
            int targetPosition = index + 1;
            if (day.getPosition() != targetPosition) {
                day.moveToPosition(targetPosition, now);
                changed.add(day);
            }
        }
        if (!changed.isEmpty()) {
            workoutDayRepository.saveAllAndFlush(changed);
        }
    }
}

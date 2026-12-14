package com.fitmanager.workout;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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
 * Casos de uso de vinculação, consulta, definição de parâmetros e posicionamento de Exercícios
 * Prescritos em Divisões de Treino no respectivo {@link AcademyScope} (TRE-05, TRE-06, ADR-0001).
 */
@Service
@Transactional
public class PrescribedExerciseService {

    private static final String EXERCISE_NOT_FOUND_MESSAGE = "Exercício não encontrado.";
    private static final String PRESCRIBED_EXERCISE_NOT_FOUND_MESSAGE =
            "Exercício prescrito não encontrado.";

    private final WorkoutPlanRepository workoutPlanRepository;
    private final WorkoutDayRepository workoutDayRepository;
    private final PrescribedExerciseRepository prescribedExerciseRepository;
    private final ExerciseRepository exerciseRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public PrescribedExerciseService(
            WorkoutPlanRepository workoutPlanRepository,
            WorkoutDayRepository workoutDayRepository,
            PrescribedExerciseRepository prescribedExerciseRepository,
            ExerciseRepository exerciseRepository,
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

    @Transactional(readOnly = true)
    public List<PrescribedExerciseResponse> list(
            AcademyScope scope, UUID workoutPlanId, UUID workoutDayId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");

        WorkoutDay workoutDay =
                findReadableDay(scope.academyId(), workoutPlanId, workoutDayId);

        List<PrescribedExercise> items =
                prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        workoutDay.getId(), scope.academyId());
        if (items.isEmpty()) {
            return List.of();
        }

        Set<UUID> exerciseIds =
                items.stream()
                        .map(PrescribedExercise::getExerciseId)
                        .collect(Collectors.toSet());
        Map<UUID, Exercise> exercisesById =
                exerciseRepository
                        .findAllReadableByIdInAndAcademyId(exerciseIds, scope.academyId())
                        .stream()
                        .collect(Collectors.toMap(Exercise::getId, Function.identity()));

        return items.stream()
                .map(
                        item -> {
                            Exercise exercise = exercisesById.get(item.getExerciseId());
                            if (exercise == null) {
                                throw missingLinkedExerciseState(item.getExerciseId());
                            }
                            return PrescribedExerciseResponse.from(item, exercise);
                        })
                .toList();
    }

    @Transactional(readOnly = true)
    public PrescribedExerciseResponse getById(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            UUID prescribedExerciseId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(prescribedExerciseId, "prescribedExerciseId não pode ser nulo.");

        WorkoutDay workoutDay =
                findReadableDay(scope.academyId(), workoutPlanId, workoutDayId);
        PrescribedExercise item =
                findPrescribedExerciseInDay(
                        prescribedExerciseId, workoutDay.getId(), scope.academyId());
        Exercise exercise =
                exerciseRepository
                        .findReadableById(item.getExerciseId(), scope.academyId())
                        .orElseThrow(() -> missingLinkedExerciseState(item.getExerciseId()));
        return PrescribedExerciseResponse.from(item, exercise);
    }

    public PrescribedExerciseResponse add(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            SavePrescribedExerciseCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Objects.requireNonNull(command.exerciseId(), "exerciseId não pode ser nulo.");

        WorkoutDay workoutDay =
                findEditableDayLocked(scope.academyId(), workoutPlanId, workoutDayId);

        Exercise exercise = findReadableCatalogExercise(command.exerciseId(), scope.academyId());
        if (!exercise.isActive()) {
            throw new BusinessRuleException(
                    "Exercício desativado não pode ser adicionado à divisão de treino.");
        }

        List<PrescribedExercise> existing =
                prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        workoutDay.getId(), scope.academyId());
        int targetPosition = resolveAddTargetPosition(existing, command.position());

        Instant now = Instant.now(clock);
        PrescribedExercise created =
                PrescribedExercise.create(
                        scope.academyId(),
                        workoutDay.getId(),
                        exercise.getId(),
                        targetPosition,
                        command.sets(),
                        command.reps(),
                        command.suggestedLoadKg(),
                        command.restSeconds(),
                        command.notes(),
                        now);

        if (command.position() != null && targetPosition <= existing.size()) {
            List<PrescribedExercise> shiftedSiblings =
                    resequenceExcludingTarget(existing, created, targetPosition, now);
            if (!shiftedSiblings.isEmpty()) {
                prescribedExerciseRepository.saveAllAndFlush(shiftedSiblings);
            }
        }
        return PrescribedExerciseResponse.from(
                prescribedExerciseRepository.saveAndFlush(created), exercise);
    }

    public PrescribedExerciseResponse update(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            UUID prescribedExerciseId,
            SavePrescribedExerciseCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(prescribedExerciseId, "prescribedExerciseId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Objects.requireNonNull(command.exerciseId(), "exerciseId não pode ser nulo.");

        WorkoutDay workoutDay =
                findEditableDayLocked(scope.academyId(), workoutPlanId, workoutDayId);
        PrescribedExercise current =
                findPrescribedExerciseInDay(
                        prescribedExerciseId, workoutDay.getId(), scope.academyId());

        Exercise targetExercise =
                findReadableCatalogExercise(command.exerciseId(), scope.academyId());
        boolean changingExercise = !targetExercise.getId().equals(current.getExerciseId());
        if (changingExercise && !targetExercise.isActive()) {
            throw new BusinessRuleException(
                    "Exercício desativado não pode ser vinculado à divisão de treino.");
        }

        Integer requestedPosition = command.position();
        List<PrescribedExercise> existing = null;
        if (requestedPosition != null) {
            existing =
                    prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                            workoutDay.getId(), scope.academyId());
            validatePositionRange(requestedPosition, existing.size());
        }

        Instant now = Instant.now(clock);
        current.updatePrescription(
                targetExercise.getId(),
                command.sets(),
                command.reps(),
                command.suggestedLoadKg(),
                command.restSeconds(),
                command.notes(),
                now);

        if (requestedPosition == null || requestedPosition == current.getPosition()) {
            return PrescribedExerciseResponse.from(
                    prescribedExerciseRepository.saveAndFlush(current), targetExercise);
        }

        List<PrescribedExercise> changedSiblings =
                resequenceExcludingTarget(existing, current, requestedPosition, now);
        current.moveToPosition(requestedPosition, now);
        List<PrescribedExercise> toSave = new ArrayList<>(changedSiblings.size() + 1);
        toSave.add(current);
        toSave.addAll(changedSiblings);
        prescribedExerciseRepository.saveAllAndFlush(toSave);
        return PrescribedExerciseResponse.from(current, targetExercise);
    }

    private WorkoutDay findReadableDay(UUID academyId, UUID workoutPlanId, UUID workoutDayId) {
        WorkoutPlan workoutPlan =
                WorkoutAccessSupport.findPlanInAcademy(
                        workoutPlanRepository, workoutPlanId, academyId);
        return WorkoutAccessSupport.findDayInPlan(
                workoutDayRepository, workoutDayId, workoutPlan.getId(), academyId);
    }

    private WorkoutDay findEditableDayLocked(
            UUID academyId, UUID workoutPlanId, UUID workoutDayId) {
        WorkoutPlan workoutPlan =
                WorkoutAccessSupport.findEditablePlanForUpdate(
                        workoutPlanRepository,
                        studentRepository,
                        membershipRepository,
                        workoutPlanId,
                        academyId);
        return WorkoutAccessSupport.findDayInPlan(
                workoutDayRepository, workoutDayId, workoutPlan.getId(), academyId);
    }

    private static List<PrescribedExercise> resequenceExcludingTarget(
            List<PrescribedExercise> existing,
            PrescribedExercise targetItem,
            int targetPosition,
            Instant now) {
        List<PrescribedExercise> reordered = new ArrayList<>(existing.size() + 1);
        for (PrescribedExercise item : existing) {
            if (!item.getId().equals(targetItem.getId())) {
                reordered.add(item);
            }
        }
        reordered.add(targetPosition - 1, targetItem);

        List<PrescribedExercise> changedSiblings = new ArrayList<>();
        for (int index = 0; index < reordered.size(); index++) {
            PrescribedExercise item = reordered.get(index);
            int desiredPosition = index + 1;
            if (!item.getId().equals(targetItem.getId()) && item.getPosition() != desiredPosition) {
                item.moveToPosition(desiredPosition, now);
                changedSiblings.add(item);
            }
        }
        return changedSiblings;
    }

    private PrescribedExercise findPrescribedExerciseInDay(
            UUID prescribedExerciseId, UUID workoutDayId, UUID academyId) {
        return prescribedExerciseRepository
                .findByIdAndWorkoutDayIdAndAcademyId(prescribedExerciseId, workoutDayId, academyId)
                .orElseThrow(
                        () ->
                                new ResourceNotFoundException(
                                        PRESCRIBED_EXERCISE_NOT_FOUND_MESSAGE));
    }

    private Exercise findReadableCatalogExercise(UUID exerciseId, UUID academyId) {
        return exerciseRepository
                .findReadableById(exerciseId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException(EXERCISE_NOT_FOUND_MESSAGE));
    }

    private static int resolveAddTargetPosition(
            List<PrescribedExercise> existing, Integer requestedPosition) {
        if (requestedPosition == null) {
            return existing.stream().mapToInt(PrescribedExercise::getPosition).max().orElse(0) + 1;
        }
        validatePositionRange(requestedPosition, existing.size() + 1);
        return requestedPosition;
    }

    private static void validatePositionRange(int position, int maxAllowedPosition) {
        if (position < 1 || position > maxAllowedPosition) {
            throw new BusinessRuleException(
                    "Posição do exercício prescrito deve estar entre 1 e "
                            + maxAllowedPosition
                            + ".");
        }
    }

    private static IllegalStateException missingLinkedExerciseState(UUID exerciseId) {
        return new IllegalStateException(
                "Exercício vinculado não encontrado no catálogo: " + exerciseId);
    }
}

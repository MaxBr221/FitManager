package com.fitmanager.workout;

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
import java.time.LocalDate;
import java.time.ZoneOffset;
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
 * Casos de uso de vinculação, consulta, definição de parâmetros, reordenação, movimentação e
 * remoção de Exercícios Prescritos em Divisões de Treino no respectivo {@link AcademyScope}
 * (TRE-05, TRE-06 e TRE-07, ADR-0001).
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

        List<PrescribedExercise> items = findDayItems(workoutDay.getId(), scope.academyId());
        return toResponsesBatch(items, scope.academyId());
    }

    @Transactional(readOnly = true)
    public List<PrescribedExerciseResponse> listOwnCurrentDayExercises(
            AcademyScope scope, UUID actorUserId, UUID workoutDayId) {
        WorkoutAccessSupport.requireStudentScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");

        Student student =
                WorkoutAccessSupport.validateOwnStudentEligibility(
                        studentRepository, membershipRepository, scope.academyId(), actorUserId);
        LocalDate todayUtc = LocalDate.ofInstant(Instant.now(clock), ZoneOffset.UTC);
        WorkoutPlan currentPlan =
                workoutPlanRepository
                        .findReleasedByStudentIdAndAcademyId(student.getId(), scope.academyId())
                        .filter(plan -> plan.isEffectiveOn(todayUtc))
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                WorkoutAccessSupport
                                                        .WORKOUT_DAY_NOT_FOUND_MESSAGE));
        WorkoutDay workoutDay =
                WorkoutAccessSupport.findDayInPlan(
                        workoutDayRepository,
                        workoutDayId,
                        currentPlan.getId(),
                        scope.academyId());
        List<PrescribedExercise> items = findDayItems(workoutDay.getId(), scope.academyId());
        return toResponsesBatch(items, scope.academyId());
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
        return PrescribedExerciseResponse.from(
                item, findLinkedExerciseOrThrow(item.getExerciseId(), scope.academyId()));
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

        List<PrescribedExercise> existing = findDayItems(workoutDay.getId(), scope.academyId());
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
            List<PrescribedExercise> ordered = insertItemAtPosition(existing, created, targetPosition);
            List<PrescribedExercise> shiftedSiblings =
                    resequenceContiguous(ordered, created.getId(), now);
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
            existing = findDayItems(workoutDay.getId(), scope.academyId());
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

        resequenceAndSaveTargetMove(existing, current, requestedPosition, now);
        return PrescribedExerciseResponse.from(current, targetExercise);
    }

    public List<PrescribedExerciseResponse> reorder(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            ReorderPrescribedExercisesCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        WorkoutDay workoutDay =
                findEditableDayLocked(scope.academyId(), workoutPlanId, workoutDayId);

        List<PrescribedExercise> orderedItems =
                WorkoutAccessSupport.resolveOrderedPermutation(
                        command.prescribedExerciseIds(),
                        () -> findDayItems(workoutDay.getId(), scope.academyId()),
                        PrescribedExercise::getId,
                        "Lista de exercícios prescritos para reordenação é obrigatória e não pode"
                                + " conter itens nulos.",
                        "Lista de exercícios prescritos para reordenação contém identificadores"
                                + " duplicados.",
                        "Reordenação deve conter exatamente todos os exercícios prescritos da"
                                + " divisão de treino.");
        List<PrescribedExercise> changed =
                resequenceContiguous(orderedItems, null, Instant.now(clock));
        if (!changed.isEmpty()) {
            prescribedExerciseRepository.saveAllAndFlush(changed);
        }
        return toResponsesBatch(orderedItems, scope.academyId());
    }

    public PrescribedExerciseResponse move(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            UUID prescribedExerciseId,
            MovePrescribedExerciseCommand command) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(prescribedExerciseId, "prescribedExerciseId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Objects.requireNonNull(command.targetWorkoutDayId(), "targetWorkoutDayId não pode ser nulo.");

        WorkoutDay sourceDay =
                findEditableDayLocked(scope.academyId(), workoutPlanId, workoutDayId);
        PrescribedExercise current =
                findPrescribedExerciseInDay(
                        prescribedExerciseId, sourceDay.getId(), scope.academyId());
        WorkoutDay targetDay =
                sourceDay.getId().equals(command.targetWorkoutDayId())
                        ? sourceDay
                        : WorkoutAccessSupport.findDayInPlan(
                                workoutDayRepository,
                                command.targetWorkoutDayId(),
                                sourceDay.getWorkoutPlanId(),
                                scope.academyId());

        Exercise linkedExercise =
                findLinkedExerciseOrThrow(current.getExerciseId(), scope.academyId());
        Instant now = Instant.now(clock);

        if (targetDay.getId().equals(sourceDay.getId())) {
            Integer requestedPosition = command.position();
            if (requestedPosition == null || requestedPosition == current.getPosition()) {
                return PrescribedExerciseResponse.from(current, linkedExercise);
            }
            List<PrescribedExercise> sourceItems = findDayItems(sourceDay.getId(), scope.academyId());
            validatePositionRange(requestedPosition, sourceItems.size());
            resequenceAndSaveTargetMove(sourceItems, current, requestedPosition, now);
            return PrescribedExerciseResponse.from(current, linkedExercise);
        }

        List<PrescribedExercise> targetExisting = findDayItems(targetDay.getId(), scope.academyId());
        int targetPosition = resolveAddTargetPosition(targetExisting, command.position());
        List<PrescribedExercise> sourceExisting = findDayItems(sourceDay.getId(), scope.academyId());

        List<PrescribedExercise> remainingSource = excludeItem(sourceExisting, current.getId());
        List<PrescribedExercise> changedSource = resequenceContiguous(remainingSource, null, now);
        List<PrescribedExercise> targetOrdered =
                insertItemAtPosition(targetExisting, current, targetPosition);
        List<PrescribedExercise> changedTarget =
                resequenceContiguous(targetOrdered, current.getId(), now);

        current.moveToDay(targetDay.getId(), targetPosition, now);
        List<PrescribedExercise> toSave =
                new ArrayList<>(1 + changedSource.size() + changedTarget.size());
        toSave.add(current);
        toSave.addAll(changedSource);
        toSave.addAll(changedTarget);
        prescribedExerciseRepository.saveAllAndFlush(toSave);
        return PrescribedExerciseResponse.from(current, linkedExercise);
    }

    public void delete(
            AcademyScope scope,
            UUID workoutPlanId,
            UUID workoutDayId,
            UUID prescribedExerciseId) {
        WorkoutAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(prescribedExerciseId, "prescribedExerciseId não pode ser nulo.");

        WorkoutDay workoutDay =
                findEditableDayLocked(scope.academyId(), workoutPlanId, workoutDayId);
        PrescribedExercise current =
                findPrescribedExerciseInDay(
                        prescribedExerciseId, workoutDay.getId(), scope.academyId());

        prescribedExerciseRepository.delete(current);
        prescribedExerciseRepository.flush();

        List<PrescribedExercise> remaining = findDayItems(workoutDay.getId(), scope.academyId());
        List<PrescribedExercise> changed =
                resequenceContiguous(remaining, null, Instant.now(clock));
        if (!changed.isEmpty()) {
            prescribedExerciseRepository.saveAllAndFlush(changed);
        }
    }

    private List<PrescribedExercise> findDayItems(UUID workoutDayId, UUID academyId) {
        return prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                workoutDayId, academyId);
    }

    private List<PrescribedExerciseResponse> toResponsesBatch(
            List<PrescribedExercise> items, UUID academyId) {
        if (items.isEmpty()) {
            return List.of();
        }
        Set<UUID> exerciseIds =
                items.stream()
                        .map(PrescribedExercise::getExerciseId)
                        .collect(Collectors.toSet());
        Map<UUID, Exercise> exercisesById =
                exerciseRepository
                        .findAllReadableByIdInAndAcademyId(exerciseIds, academyId)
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

    private Exercise findLinkedExerciseOrThrow(UUID exerciseId, UUID academyId) {
        return exerciseRepository
                .findReadableById(exerciseId, academyId)
                .orElseThrow(() -> missingLinkedExerciseState(exerciseId));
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

    private void resequenceAndSaveTargetMove(
            List<PrescribedExercise> existing,
            PrescribedExercise targetItem,
            int requestedPosition,
            Instant now) {
        List<PrescribedExercise> ordered =
                insertItemAtPosition(existing, targetItem, requestedPosition);
        List<PrescribedExercise> changedSiblings =
                resequenceContiguous(ordered, targetItem.getId(), now);
        targetItem.moveToPosition(requestedPosition, now);
        List<PrescribedExercise> toSave = new ArrayList<>(changedSiblings.size() + 1);
        toSave.add(targetItem);
        toSave.addAll(changedSiblings);
        prescribedExerciseRepository.saveAllAndFlush(toSave);
    }

    private static List<PrescribedExercise> insertItemAtPosition(
            List<PrescribedExercise> existing, PrescribedExercise targetItem, int targetPosition) {
        List<PrescribedExercise> reordered = excludeItem(existing, targetItem.getId());
        reordered.add(targetPosition - 1, targetItem);
        return reordered;
    }

    private static List<PrescribedExercise> excludeItem(
            List<PrescribedExercise> existing, UUID excludedId) {
        List<PrescribedExercise> remaining = new ArrayList<>(existing.size());
        for (PrescribedExercise item : existing) {
            if (!item.getId().equals(excludedId)) {
                remaining.add(item);
            }
        }
        return remaining;
    }

    private static List<PrescribedExercise> resequenceContiguous(
            List<PrescribedExercise> orderedItems, UUID skipItemId, Instant now) {
        List<PrescribedExercise> changed = new ArrayList<>();
        for (int index = 0; index < orderedItems.size(); index++) {
            PrescribedExercise item = orderedItems.get(index);
            int desiredPosition = index + 1;
            if ((skipItemId == null || !item.getId().equals(skipItemId))
                    && item.getPosition() != desiredPosition) {
                item.moveToPosition(desiredPosition, now);
                changed.add(item);
            }
        }
        return changed;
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

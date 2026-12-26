package com.fitmanager.exercise;

import com.fitmanager.academy.AcademyPlanLimitService;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyIsolationPolicy;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de criação, atualização e ciclo de vida de Exercícios Personalizados exclusivos da
 * academia no respectivo {@link AcademyScope} (Recurso Privado de Academia, ADR-0001).
 */
@Service
@Transactional
public class CustomExerciseService {

    private static final String CUSTOM_NAME_INDEX = "uq_exercises_academy_name";
    private static final String DUPLICATE_CUSTOM_NAME_MESSAGE =
            "Já existe um exercício personalizado com este nome nesta academia.";

    private final ExerciseRepository exerciseRepository;
    private final AcademyPlanLimitService planLimitService;
    private final Clock clock;

    public CustomExerciseService(
            ExerciseRepository exerciseRepository,
            AcademyPlanLimitService planLimitService,
            Clock clock) {
        this.exerciseRepository =
                Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
        this.planLimitService =
                Objects.requireNonNull(planLimitService, "planLimitService não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public ExerciseResponse create(AcademyScope scope, SaveCustomExerciseCommand command) {
        requireProfessionalScope(scope);
        Objects.requireNonNull(command, "command não pode ser nulo.");

        Exercise exercise =
                Exercise.createCustom(
                        scope.academyId(),
                        command.name(),
                        command.muscleGroup(),
                        command.equipment(),
                        command.description(),
                        command.videoUrl(),
                        Instant.now(clock));

        if (exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                scope.academyId(), exercise.getName())) {
            throw duplicateCustomNameConflict();
        }
        planLimitService.checkCanActivateCustomExercise(
                scope.academyId(),
                () -> exerciseRepository.countActiveCustomByAcademyId(scope.academyId()));
        return saveAndFlushHandlingCustomNameConflict(exercise);
    }

    public ExerciseResponse update(
            AcademyScope scope, UUID exerciseId, SaveCustomExerciseCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Exercise exercise = findMutableOwnedExercise(scope, exerciseId);

        String normalizedName = Exercise.normalizeName(command.name());
        String normalizedDescription = Exercise.normalizeDescription(command.description());
        String normalizedVideoUrl = Exercise.normalizeVideoUrl(command.videoUrl());

        if (exerciseRepository.existsCustomByAcademyIdAndNormalizedNameAndIdNot(
                scope.academyId(), normalizedName, exerciseId)) {
            throw duplicateCustomNameConflict();
        }

        exercise.updateDetails(
                normalizedName,
                command.muscleGroup(),
                command.equipment(),
                normalizedDescription,
                normalizedVideoUrl,
                Instant.now(clock));
        return saveAndFlushHandlingCustomNameConflict(exercise);
    }

    public ExerciseResponse deactivate(AcademyScope scope, UUID exerciseId) {
        return transitionLifecycle(
                scope, exerciseId, exercise -> exercise.deactivate(Instant.now(clock)));
    }

    public ExerciseResponse reactivate(AcademyScope scope, UUID exerciseId) {
        Exercise exercise = findMutableOwnedExercise(scope, exerciseId);
        if (!exercise.isActive()) {
            planLimitService.checkCanActivateCustomExercise(
                    scope.academyId(),
                    () -> exerciseRepository.countActiveCustomByAcademyId(scope.academyId()));
        }
        exercise.reactivate(Instant.now(clock));
        return ExerciseResponse.from(exerciseRepository.saveAndFlush(exercise));
    }

    private ExerciseResponse transitionLifecycle(
            AcademyScope scope, UUID exerciseId, Consumer<Exercise> transition) {
        Exercise exercise = findMutableOwnedExercise(scope, exerciseId);
        transition.accept(exercise);
        return ExerciseResponse.from(exerciseRepository.saveAndFlush(exercise));
    }

    private Exercise findMutableOwnedExercise(AcademyScope scope, UUID exerciseId) {
        requireProfessionalScope(scope);
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Exercise exercise =
                exerciseRepository
                        .findReadableById(exerciseId, scope.academyId())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Exercício não encontrado."));
        AcademyIsolationPolicy.requireMutableOwned(scope, exercise.getAcademyId());
        return exercise;
    }

    private ExerciseResponse saveAndFlushHandlingCustomNameConflict(Exercise exercise) {
        return ExerciseResponse.from(
                ExerciseUniqueConstraintSupport.saveAndFlushHandlingNameConflict(
                        exerciseRepository,
                        exercise,
                        CUSTOM_NAME_INDEX,
                        DUPLICATE_CUSTOM_NAME_MESSAGE));
    }

    private static ConflictException duplicateCustomNameConflict() {
        return new ConflictException(DUPLICATE_CUSTOM_NAME_MESSAGE);
    }

    private static void requireProfessionalScope(AcademyScope scope) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem gerenciar exercícios"
                            + " personalizados.");
        }
    }
}

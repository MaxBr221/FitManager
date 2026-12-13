package com.fitmanager.exercise;

import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso administrativos para curadoria, consulta e atualização da biblioteca padrão de
 * exercícios (Recurso Global Compartilhado, ADR-0001).
 */
@Service
@Transactional
public class StandardExerciseService {

    private static final String GLOBAL_NAME_INDEX = "uq_exercises_global_name";
    private static final String DUPLICATE_GLOBAL_NAME_MESSAGE =
            "Já existe um exercício padrão com este nome.";

    private final ExerciseRepository exerciseRepository;
    private final Clock clock;

    public StandardExerciseService(ExerciseRepository exerciseRepository, Clock clock) {
        this.exerciseRepository =
                Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public StandardExerciseResponse create(SaveStandardExerciseCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Exercise exercise =
                Exercise.createGlobal(
                        command.name(),
                        command.muscleGroup(),
                        command.equipment(),
                        command.description(),
                        command.videoUrl(),
                        Instant.now(clock));
        if (exerciseRepository.existsGlobalByNormalizedName(exercise.getName())) {
            throw duplicateGlobalNameConflict();
        }
        return saveAndFlushHandlingGlobalNameConflict(exercise);
    }

    @Transactional(readOnly = true)
    public List<StandardExerciseResponse> list(Boolean active) {
        List<Exercise> exercises =
                active == null
                        ? exerciseRepository.findAllGlobal()
                        : exerciseRepository.findAllGlobalByActive(active);
        return exercises.stream().map(StandardExerciseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public StandardExerciseResponse getById(UUID exerciseId) {
        return StandardExerciseResponse.from(findGlobalExerciseOrThrow(exerciseId));
    }

    public StandardExerciseResponse update(UUID exerciseId, SaveStandardExerciseCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Exercise exercise = findGlobalExerciseOrThrow(exerciseId);
        String normalizedName = Exercise.normalizeName(command.name());
        String normalizedDescription = Exercise.normalizeDescription(command.description());
        String normalizedVideoUrl = Exercise.normalizeVideoUrl(command.videoUrl());
        if (exerciseRepository.existsGlobalByNormalizedNameAndIdNot(normalizedName, exerciseId)) {
            throw duplicateGlobalNameConflict();
        }
        exercise.updateDetails(
                normalizedName,
                command.muscleGroup(),
                command.equipment(),
                normalizedDescription,
                normalizedVideoUrl,
                Instant.now(clock));
        return saveAndFlushHandlingGlobalNameConflict(exercise);
    }

    public StandardExerciseResponse updateVideo(
            UUID exerciseId, UpdateExerciseVideoCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        return applyMutation(
                exerciseId, exercise -> exercise.updateVideoUrl(command.videoUrl(), Instant.now(clock)));
    }

    public StandardExerciseResponse deactivate(UUID exerciseId) {
        return applyMutation(
                exerciseId, exercise -> exercise.deactivate(Instant.now(clock)));
    }

    public StandardExerciseResponse reactivate(UUID exerciseId) {
        return applyMutation(
                exerciseId, exercise -> exercise.reactivate(Instant.now(clock)));
    }

    private StandardExerciseResponse applyMutation(
            UUID exerciseId, Consumer<Exercise> mutation) {
        Exercise exercise = findGlobalExerciseOrThrow(exerciseId);
        mutation.accept(exercise);
        return StandardExerciseResponse.from(exerciseRepository.saveAndFlush(exercise));
    }

    private StandardExerciseResponse saveAndFlushHandlingGlobalNameConflict(Exercise exercise) {
        return StandardExerciseResponse.from(
                ExerciseUniqueConstraintSupport.saveAndFlushHandlingNameConflict(
                        exerciseRepository,
                        exercise,
                        GLOBAL_NAME_INDEX,
                        DUPLICATE_GLOBAL_NAME_MESSAGE));
    }

    private static ConflictException duplicateGlobalNameConflict() {
        return new ConflictException(DUPLICATE_GLOBAL_NAME_MESSAGE);
    }

    private Exercise findGlobalExerciseOrThrow(UUID exerciseId) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        return exerciseRepository
                .findGlobalById(exerciseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Exercício padrão não encontrado."));
    }
}

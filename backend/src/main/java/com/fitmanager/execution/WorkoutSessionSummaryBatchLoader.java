package com.fitmanager.execution;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Carregador em lote de resumos planejado vs realizado por sessão de treino, evitando consultas N+1
 * entre os módulos de execução e dashboard (EVO-05, DSH-04, ADR-0001).
 */
public final class WorkoutSessionSummaryBatchLoader {

    private WorkoutSessionSummaryBatchLoader() {}

    public static Map<UUID, WorkoutSessionSummaryResponse> loadBySessionIds(
            List<UUID> sessionIds,
            UUID academyId,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository) {
        Objects.requireNonNull(sessionIds, "sessionIds não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(
                executedExerciseRepository, "executedExerciseRepository não pode ser nulo.");
        Objects.requireNonNull(
                executedSetRepository, "executedSetRepository não pode ser nulo.");

        if (sessionIds.isEmpty()) {
            return Map.of();
        }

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

        return sessionIds.stream()
                .distinct()
                .collect(
                        Collectors.toMap(
                                sessionId -> sessionId,
                                sessionId ->
                                        toSummary(
                                                exercisesBySessionId.getOrDefault(
                                                        sessionId, List.of()),
                                                setsByExerciseId)));
    }

    private static WorkoutSessionSummaryResponse toSummary(
            List<ExecutedExercise> sessionExercises,
            Map<UUID, List<ExecutedSet>> setsByExerciseId) {
        if (sessionExercises.isEmpty()) {
            return WorkoutSessionSummaryResponse.from(List.of());
        }
        List<ExecutedExerciseResponse> exerciseResponses =
                sessionExercises.stream()
                        .map(
                                exercise ->
                                        ExecutedExerciseResponse.from(
                                                exercise,
                                                setsByExerciseId.getOrDefault(
                                                        exercise.getId(), List.of())))
                        .toList();
        return WorkoutSessionSummaryResponse.from(exerciseResponses);
    }
}

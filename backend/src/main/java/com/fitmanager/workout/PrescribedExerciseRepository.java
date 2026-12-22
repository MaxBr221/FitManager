package com.fitmanager.workout;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Exercícios Prescritos por divisão de treino (ADR-0001). */
public interface PrescribedExerciseRepository extends JpaRepository<PrescribedExercise, UUID> {

    /** Projeção escalar agregada de exercícios por divisão de treino. */
    interface WorkoutDayExerciseCount {
        UUID getWorkoutDayId();

        long getExerciseCount();
    }

    Optional<PrescribedExercise> findByIdAndAcademyId(UUID id, UUID academyId);

    Optional<PrescribedExercise> findByIdAndWorkoutDayIdAndAcademyId(
            UUID id, UUID workoutDayId, UUID academyId);

    boolean existsByWorkoutDayIdAndAcademyId(UUID workoutDayId, UUID academyId);

    /**
     * Consulta interna para buscar exercícios de múltiplas divisões; chamadores devem usar {@link
     * #findAllByWorkoutDayIdInAndAcademyId} para tratar coleções vazias ou nulas com segurança.
     */
    @Query(
            """
            SELECT pe
            FROM PrescribedExercise pe
            WHERE pe.workoutDayId = :workoutDayId
              AND pe.academyId = :academyId
            ORDER BY pe.position ASC, pe.id ASC
            """)
    List<PrescribedExercise> findAllByWorkoutDayIdAndAcademyId(
            @Param("workoutDayId") UUID workoutDayId, @Param("academyId") UUID academyId);

    /**
     * Consulta interna para buscar exercícios de múltiplas divisões; chamadores devem usar {@link
     * #findAllByWorkoutDayIdInAndAcademyId} para tratar coleções vazias ou nulas com segurança.
     */
    @Query(
            """
            SELECT pe
            FROM PrescribedExercise pe
            WHERE pe.workoutDayId IN :workoutDayIds
              AND pe.academyId = :academyId
            ORDER BY pe.workoutDayId ASC, pe.position ASC, pe.id ASC
            """)
    List<PrescribedExercise> findAllByWorkoutDayIdsExact(
            @Param("workoutDayIds") Collection<UUID> workoutDayIds,
            @Param("academyId") UUID academyId);

    @Query(
            """
            SELECT pe.workoutDayId AS workoutDayId, COUNT(pe.id) AS exerciseCount
            FROM PrescribedExercise pe
            WHERE pe.workoutDayId IN :workoutDayIds
              AND pe.academyId = :academyId
            GROUP BY pe.workoutDayId
            """)
    List<WorkoutDayExerciseCount> countByWorkoutDayIdsExact(
            @Param("workoutDayIds") Collection<UUID> workoutDayIds,
            @Param("academyId") UUID academyId);

    default List<PrescribedExercise> findAllByWorkoutDayIdInAndAcademyId(
            Collection<UUID> workoutDayIds, UUID academyId) {
        if (academyId == null || workoutDayIds == null || workoutDayIds.isEmpty()) {
            return List.of();
        }
        return findAllByWorkoutDayIdsExact(workoutDayIds, academyId);
    }

    default Map<UUID, Integer> countByWorkoutDayIdsAndAcademyId(
            Collection<UUID> workoutDayIds, UUID academyId) {
        if (academyId == null || workoutDayIds == null || workoutDayIds.isEmpty()) {
            return Map.of();
        }
        List<WorkoutDayExerciseCount> rows = countByWorkoutDayIdsExact(workoutDayIds, academyId);
        Map<UUID, Integer> counts = new HashMap<>(rows.size() * 2);
        for (WorkoutDayExerciseCount row : rows) {
            counts.put(row.getWorkoutDayId(), Math.toIntExact(row.getExerciseCount()));
        }
        return counts;
    }
}

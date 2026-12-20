package com.fitmanager.execution;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Exercícios Executados em uma Sessão de Treino (ADR-0001). */
public interface ExecutedExerciseRepository extends JpaRepository<ExecutedExercise, UUID> {

    Optional<ExecutedExercise> findByIdAndAcademyId(UUID id, UUID academyId);

    Optional<ExecutedExercise> findByIdAndWorkoutSessionIdAndAcademyId(
            UUID id, UUID workoutSessionId, UUID academyId);

    boolean existsByWorkoutSessionIdAndAcademyId(UUID workoutSessionId, UUID academyId);

    @Query(
            """
            SELECT COALESCE(MAX(ee.position), 0)
            FROM ExecutedExercise ee
            WHERE ee.workoutSessionId = :workoutSessionId
              AND ee.academyId = :academyId
            """)
    int findMaxPositionByWorkoutSessionIdAndAcademyId(
            @Param("workoutSessionId") UUID workoutSessionId,
            @Param("academyId") UUID academyId);

    @Query(
            """
            SELECT ee
            FROM ExecutedExercise ee
            WHERE ee.workoutSessionId = :workoutSessionId
              AND ee.academyId = :academyId
            ORDER BY ee.position ASC, ee.id ASC
            """)
    List<ExecutedExercise> findAllByWorkoutSessionIdAndAcademyId(
            @Param("workoutSessionId") UUID workoutSessionId,
            @Param("academyId") UUID academyId);

    /**
     * Consulta interna em lote; chamadores devem usar {@link
     * #findAllByWorkoutSessionIdInAndAcademyId} para tratar coleções vazias ou nulas com segurança.
     */
    @Query(
            """
            SELECT ee
            FROM ExecutedExercise ee
            WHERE ee.workoutSessionId IN :workoutSessionIds
              AND ee.academyId = :academyId
            ORDER BY ee.workoutSessionId ASC, ee.position ASC, ee.id ASC
            """)
    List<ExecutedExercise> findAllByWorkoutSessionIdsExact(
            @Param("workoutSessionIds") Collection<UUID> workoutSessionIds,
            @Param("academyId") UUID academyId);

    default List<ExecutedExercise> findAllByWorkoutSessionIdInAndAcademyId(
            Collection<UUID> workoutSessionIds, UUID academyId) {
        if (academyId == null || workoutSessionIds == null || workoutSessionIds.isEmpty()) {
            return List.of();
        }
        return findAllByWorkoutSessionIdsExact(workoutSessionIds, academyId);
    }

    @Query(
            """
            SELECT new com.fitmanager.execution.WorkoutSessionExerciseProjection(
                ws.id, ws.startedAt, ee.id
            )
            FROM ExecutedExercise ee
            JOIN WorkoutSession ws
              ON ws.id = ee.workoutSessionId
             AND ws.academyId = ee.academyId
            WHERE ee.academyId = :academyId
              AND ws.studentId = :studentId
              AND ws.status = com.fitmanager.execution.WorkoutSessionStatus.COMPLETED
              AND ee.exerciseId = :exerciseId
              AND ws.startedAt >= :from
              AND ws.startedAt <= :to
            ORDER BY ws.startedAt ASC, ws.id ASC, ee.position ASC, ee.id ASC
            """)
    List<WorkoutSessionExerciseProjection> findCompletedSessionExercisesByExerciseInRange(
            @Param("academyId") UUID academyId,
            @Param("studentId") UUID studentId,
            @Param("exerciseId") UUID exerciseId,
            @Param("from") Instant from,
            @Param("to") Instant to);
}

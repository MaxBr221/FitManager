package com.fitmanager.execution;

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
}

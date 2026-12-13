package com.fitmanager.workout;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Divisões de Treino ordenadas por ficha (ADR-0001). */
public interface WorkoutDayRepository extends JpaRepository<WorkoutDay, UUID> {

    Optional<WorkoutDay> findByIdAndAcademyId(UUID id, UUID academyId);

    Optional<WorkoutDay> findByIdAndWorkoutPlanIdAndAcademyId(
            UUID id, UUID workoutPlanId, UUID academyId);

    @Query(
            """
            SELECT wd
            FROM WorkoutDay wd
            WHERE wd.workoutPlanId = :workoutPlanId
              AND wd.academyId = :academyId
            ORDER BY wd.position ASC, wd.id ASC
            """)
    List<WorkoutDay> findAllByWorkoutPlanIdAndAcademyId(
            @Param("workoutPlanId") UUID workoutPlanId, @Param("academyId") UUID academyId);
}

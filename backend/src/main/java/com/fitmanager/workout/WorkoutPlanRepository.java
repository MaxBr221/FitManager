package com.fitmanager.workout;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Fichas de Treino privadas por Academia (ADR-0001). */
public interface WorkoutPlanRepository extends JpaRepository<WorkoutPlan, UUID> {

    Optional<WorkoutPlan> findByIdAndAcademyId(UUID id, UUID academyId);

    @Query(
            """
            SELECT wp
            FROM WorkoutPlan wp
            WHERE wp.studentId = :studentId
              AND wp.academyId = :academyId
              AND wp.status = com.fitmanager.workout.WorkoutPlanStatus.RELEASED
            """)
    Optional<WorkoutPlan> findReleasedByStudentIdAndAcademyId(
            @Param("studentId") UUID studentId, @Param("academyId") UUID academyId);

    List<WorkoutPlan> findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
            UUID studentId, UUID academyId);

    List<WorkoutPlan> findAllByAcademyIdAndStatusOrderByUpdatedAtDescIdDesc(
            UUID academyId, WorkoutPlanStatus status);
}

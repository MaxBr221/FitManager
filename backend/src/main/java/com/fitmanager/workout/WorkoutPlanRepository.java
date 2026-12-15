package com.fitmanager.workout;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Fichas de Treino privadas por Academia (ADR-0001). */
public interface WorkoutPlanRepository extends JpaRepository<WorkoutPlan, UUID> {

    Optional<WorkoutPlan> findByIdAndAcademyId(UUID id, UUID academyId);

    @Query(
            """
            SELECT wp.studentId
            FROM WorkoutPlan wp
            WHERE wp.id = :id
              AND wp.academyId = :academyId
            """)
    Optional<UUID> findStudentIdByIdAndAcademyId(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT wp FROM WorkoutPlan wp WHERE wp.id = :id AND wp.academyId = :academyId")
    Optional<WorkoutPlan> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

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

    List<WorkoutPlan> findAllByStudentIdAndAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
            UUID studentId, UUID academyId, WorkoutPlanStatus status);

    List<WorkoutPlan> findAllByStudentIdAndAcademyIdAndStatusOrderByArchivedAtDescIdDesc(
            UUID studentId, UUID academyId, WorkoutPlanStatus status);

    List<WorkoutPlan> findAllByAcademyIdAndStatusOrderByUpdatedAtDescIdDesc(
            UUID academyId, WorkoutPlanStatus status);
}

package com.fitmanager.execution;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Sessões de Treino executadas por Alunos (ADR-0001). */
public interface WorkoutSessionRepository
        extends JpaRepository<WorkoutSession, UUID>, WorkoutSessionRepositoryCustom {

    Optional<WorkoutSession> findByIdAndAcademyId(UUID id, UUID academyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ws FROM WorkoutSession ws WHERE ws.id = :id AND ws.academyId = :academyId")
    Optional<WorkoutSession> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    @Query(
            """
            SELECT ws
            FROM WorkoutSession ws
            WHERE ws.studentId = :studentId
              AND ws.academyId = :academyId
              AND ws.status = com.fitmanager.execution.WorkoutSessionStatus.IN_PROGRESS
            """)
    Optional<WorkoutSession> findInProgressByStudentIdAndAcademyId(
            @Param("studentId") UUID studentId, @Param("academyId") UUID academyId);

    boolean existsByStudentIdAndAcademyIdAndStatus(
            UUID studentId, UUID academyId, WorkoutSessionStatus status);

    List<WorkoutSession> findAllByStudentIdAndAcademyIdOrderByStartedAtDescIdDesc(
            UUID studentId, UUID academyId);

    List<WorkoutSession> findAllByStudentIdAndAcademyIdAndStatusOrderByStartedAtDescIdDesc(
            UUID studentId, UUID academyId, WorkoutSessionStatus status);

    List<WorkoutSession> findAllByAcademyIdAndWorkoutPlanIdOrderByStartedAtDescIdDesc(
            UUID academyId, UUID workoutPlanId);

    List<WorkoutSession> findAllByAcademyIdOrderByStartedAtDescIdDesc(UUID academyId);

    @Query(
            """
            SELECT ws
            FROM WorkoutSession ws
            WHERE ws.academyId = :academyId
              AND ws.studentId = :studentId
              AND ws.status = com.fitmanager.execution.WorkoutSessionStatus.COMPLETED
              AND ws.startedAt >= :from
              AND ws.startedAt <= :to
            ORDER BY ws.startedAt ASC, ws.id ASC
            """)
    List<WorkoutSession> findCompletedInRangeByStudentIdAndAcademyId(
            @Param("academyId") UUID academyId,
            @Param("studentId") UUID studentId,
            @Param("from") Instant from,
            @Param("to") Instant to);
}

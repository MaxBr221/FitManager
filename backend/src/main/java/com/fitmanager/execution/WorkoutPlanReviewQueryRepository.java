package com.fitmanager.execution;

import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.workout.WorkoutPlanStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Consulta agregada somente leitura das fichas liberadas de alunos ativos com métricas de uso
 * real concluído para avaliação informativa de revisão (EVO-08, ADR-0001).
 */
@Repository
class WorkoutPlanReviewQueryRepository {

    private static final String FIND_CANDIDATES_JPQL =
            """
            SELECT new com.fitmanager.execution.WorkoutPlanReviewProjection(
                wp.id, wp.title, wp.studentId, s.name, s.email,
                wp.startsOn, wp.endsOn, wp.releasedAt,
                COUNT(ws.id), MAX(ws.startedAt)
            )
            FROM WorkoutPlan wp
            JOIN Student s
              ON s.id = wp.studentId
             AND s.academyId = :academyId
            JOIN UserAcademyMembership m
              ON m.id = s.membershipId
             AND m.academy.id = :academyId
             AND m.role = :studentRole
             AND m.active = true
            JOIN m.user u
            LEFT JOIN WorkoutSession ws
              ON ws.academyId = :academyId
             AND ws.workoutPlanId = wp.id
             AND ws.status = :completedStatus
            WHERE wp.academyId = :academyId
              AND wp.status = :releasedStatus
              AND u.status = :activeUserStatus
            GROUP BY wp.id, wp.title, wp.studentId, s.name, s.email,
                     wp.startsOn, wp.endsOn, wp.releasedAt
            """;

    private final EntityManager entityManager;

    WorkoutPlanReviewQueryRepository(EntityManager entityManager) {
        this.entityManager = Objects.requireNonNull(entityManager, "entityManager não pode ser nulo.");
    }

    List<WorkoutPlanReviewProjection> findReleasedPlanCandidates(UUID academyId) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        TypedQuery<WorkoutPlanReviewProjection> query =
                entityManager.createQuery(FIND_CANDIDATES_JPQL, WorkoutPlanReviewProjection.class);
        query.setParameter("academyId", academyId);
        query.setParameter("studentRole", MembershipRole.STUDENT);
        query.setParameter("activeUserStatus", UserStatus.ACTIVE);
        query.setParameter("releasedStatus", WorkoutPlanStatus.RELEASED);
        query.setParameter("completedStatus", WorkoutSessionStatus.COMPLETED);
        return query.getResultList();
    }
}

package com.fitmanager.dashboard;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Consulta JPQL dinâmica tipada para o feed de atividade recente da academia, aproveitando o
 * índice {@code idx_workout_sessions_academy_started} (V13, DSH-04, ADR-0001).
 */
@Repository
class DashboardRecentActivityQueryRepository {

    private static final String SELECT_PROJECTION =
            """
            SELECT new com.fitmanager.dashboard.DashboardRecentActivityRowProjection(
                ws.id, ws.studentId, s.name, ws.workoutPlanId, wp.title,
                ws.status, ws.startedAt, ws.completedAt, ws.cancelledAt
            )
            FROM WorkoutSession ws
            JOIN Student s
              ON s.id = ws.studentId
             AND s.academyId = :academyId
            LEFT JOIN WorkoutPlan wp
              ON wp.id = ws.workoutPlanId
             AND wp.academyId = :academyId
            WHERE ws.academyId = :academyId
              AND ws.startedAt >= :cutoffAt
            """;

    private static final String COUNT_RECENT_JPQL =
            """
            SELECT COUNT(ws.id)
            FROM WorkoutSession ws
            WHERE ws.academyId = :academyId
              AND ws.startedAt >= :cutoffAt
            """;

    private static final String ORDER_BY_RECENT = " ORDER BY ws.startedAt DESC, ws.id DESC";

    private final EntityManager entityManager;

    DashboardRecentActivityQueryRepository(EntityManager entityManager) {
        this.entityManager = Objects.requireNonNull(entityManager, "entityManager não pode ser nulo.");
    }

    List<DashboardRecentActivityRowProjection> findRecentSessions(
            UUID academyId, Instant cutoffAt, DashboardRecentActivityQuery query) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(cutoffAt, "cutoffAt não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");

        StringBuilder jpql = new StringBuilder(SELECT_PROJECTION);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("academyId", academyId);
        params.put("cutoffAt", cutoffAt);

        if (query.status() != null) {
            jpql.append(" AND ws.status = :status");
            params.put("status", query.status());
        }
        jpql.append(ORDER_BY_RECENT);

        TypedQuery<DashboardRecentActivityRowProjection> typedQuery =
                entityManager.createQuery(jpql.toString(), DashboardRecentActivityRowProjection.class);
        params.forEach(typedQuery::setParameter);
        typedQuery.setMaxResults(query.limit());
        return typedQuery.getResultList();
    }

    long countRecentSessions(UUID academyId, Instant cutoffAt) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(cutoffAt, "cutoffAt não pode ser nulo.");

        TypedQuery<Long> countQuery = entityManager.createQuery(COUNT_RECENT_JPQL, Long.class);
        countQuery.setParameter("academyId", academyId);
        countQuery.setParameter("cutoffAt", cutoffAt);
        return countQuery.getSingleResult();
    }
}

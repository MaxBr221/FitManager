package com.fitmanager.execution;

import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.UserStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

/**
 * Implementação JPQL dinâmica tipada para histórico paginado (EVO-05) e identificação paginada de
 * alunos ativos sem registros recentes de treino concluído (EVO-07).
 */
class WorkoutSessionRepositoryImpl implements WorkoutSessionRepositoryCustom {

    private static final String ORDER_BY_STARTED_DESC = " ORDER BY ws.startedAt DESC, ws.id DESC";
    private static final String INACTIVE_ELIGIBILITY_FROM =
            """
            FROM Student s
            JOIN UserAcademyMembership m
              ON m.id = s.membershipId
             AND m.academy.id = :academyId
             AND m.role = :studentRole
             AND m.active = true
            JOIN m.user u
            """;

    private final EntityManager entityManager;

    WorkoutSessionRepositoryImpl(EntityManager entityManager) {
        this.entityManager = Objects.requireNonNull(entityManager, "entityManager não pode ser nulo.");
    }

    @Override
    public Page<WorkoutSession> searchHistory(
            UUID academyId, UUID studentId, WorkoutSessionHistoryQuery query) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");

        StringBuilder where =
                new StringBuilder(" FROM WorkoutSession ws WHERE ws.academyId = :academyId")
                        .append(" AND ws.studentId = :studentId");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("academyId", academyId);
        params.put("studentId", studentId);

        if (query.status() != null) {
            where.append(" AND ws.status = :status");
            params.put("status", query.status());
        }
        if (query.workoutPlanId() != null) {
            where.append(" AND ws.workoutPlanId = :workoutPlanId");
            params.put("workoutPlanId", query.workoutPlanId());
        }
        if (query.from() != null) {
            where.append(" AND ws.startedAt >= :from");
            params.put("from", query.from());
        }
        if (query.to() != null) {
            where.append(" AND ws.startedAt <= :to");
            params.put("to", query.to());
        }

        Pageable pageable = PageRequest.of(query.page(), query.size());
        long offset = pageable.getOffset();
        if (offset > Integer.MAX_VALUE) {
            return new PageImpl<>(List.of(), pageable, executeCount(where, params));
        }

        TypedQuery<WorkoutSession> contentQuery =
                entityManager.createQuery(
                        "SELECT ws" + where + ORDER_BY_STARTED_DESC, WorkoutSession.class);
        bindParams(contentQuery, params);
        contentQuery.setFirstResult((int) offset);
        contentQuery.setMaxResults(pageable.getPageSize());
        List<WorkoutSession> content = contentQuery.getResultList();

        return PageableExecutionUtils.getPage(
                content, pageable, () -> executeCount(where, params));
    }

    private long executeCount(StringBuilder where, Map<String, Object> params) {
        TypedQuery<Long> countQuery =
                entityManager.createQuery("SELECT COUNT(ws.id)" + where, Long.class);
        bindParams(countQuery, params);
        return countQuery.getSingleResult();
    }

    @Override
    public Page<InactiveStudentProjection> findInactiveStudents(
            UUID academyId, Instant cutoffAt, InactiveStudentsQuery query) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(cutoffAt, "cutoffAt não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");

        String jpql =
                """
                SELECT new com.fitmanager.execution.InactiveStudentProjection(
                    s.id, s.name, s.email, s.createdAt, MAX(ws.startedAt)
                )
                """
                        + INACTIVE_ELIGIBILITY_FROM
                        + """
                        LEFT JOIN WorkoutSession ws
                          ON ws.academyId = :academyId
                         AND ws.studentId = s.id
                         AND ws.status = :completedStatus
                        WHERE s.academyId = :academyId
                          AND u.status = :activeUserStatus
                          AND s.createdAt <= :cutoffAt
                        GROUP BY s.id, s.name, s.email, s.createdAt
                        HAVING MAX(ws.startedAt) IS NULL OR MAX(ws.startedAt) < :cutoffAt
                        ORDER BY CASE WHEN MAX(ws.startedAt) IS NULL THEN 0 ELSE 1 END ASC,
                                 MAX(ws.startedAt) ASC,
                                 LOWER(s.name) ASC,
                                 s.id ASC
                        """;
        String countJpql =
                "SELECT COUNT(s.id)\n"
                        + INACTIVE_ELIGIBILITY_FROM
                        + """
                        WHERE s.academyId = :academyId
                          AND u.status = :activeUserStatus
                          AND s.createdAt <= :cutoffAt
                          AND NOT EXISTS (
                              SELECT 1
                              FROM WorkoutSession ws
                              WHERE ws.academyId = :academyId
                                AND ws.studentId = s.id
                                AND ws.status = :completedStatus
                                AND ws.startedAt >= :cutoffAt
                          )
                        """;

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("academyId", academyId);
        params.put("studentRole", MembershipRole.STUDENT);
        params.put("activeUserStatus", UserStatus.ACTIVE);
        params.put("completedStatus", WorkoutSessionStatus.COMPLETED);
        params.put("cutoffAt", cutoffAt);

        Pageable pageable = PageRequest.of(query.page(), query.size());
        long offset = pageable.getOffset();
        if (offset > Integer.MAX_VALUE) {
            return new PageImpl<>(List.of(), pageable, executeInactiveCount(countJpql, params));
        }

        TypedQuery<InactiveStudentProjection> contentQuery =
                entityManager.createQuery(jpql, InactiveStudentProjection.class);
        bindParams(contentQuery, params);
        contentQuery.setFirstResult((int) offset);
        contentQuery.setMaxResults(pageable.getPageSize());
        List<InactiveStudentProjection> content = contentQuery.getResultList();

        return PageableExecutionUtils.getPage(
                content, pageable, () -> executeInactiveCount(countJpql, params));
    }

    private long executeInactiveCount(String countJpql, Map<String, Object> params) {
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        bindParams(countQuery, params);
        return countQuery.getSingleResult();
    }

    private static void bindParams(TypedQuery<?> query, Map<String, Object> params) {
        params.forEach(query::setParameter);
    }
}

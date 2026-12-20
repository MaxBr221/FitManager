package com.fitmanager.execution;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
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
 * Implementação JPQL dinâmica tipada para evitar parâmetros nulos não tipados no PostgreSQL ao
 * combinar filtros opcionais do histórico de sessões (EVO-05).
 */
class WorkoutSessionRepositoryImpl implements WorkoutSessionRepositoryCustom {

    private static final String ORDER_BY_STARTED_DESC = " ORDER BY ws.startedAt DESC, ws.id DESC";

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

    private static void bindParams(TypedQuery<?> query, Map<String, Object> params) {
        params.forEach(query::setParameter);
    }
}

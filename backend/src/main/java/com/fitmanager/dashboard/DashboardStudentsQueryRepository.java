package com.fitmanager.dashboard;

import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.workout.WorkoutPlanStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

/**
 * Consulta paginada dinâmica de alunos com sua ficha RELEASED atual e contagens em lote de fichas
 * DRAFT/ARCHIVED, isolada por academia e sem N+1 (DSH-02, ADR-0001).
 */
@Repository
class DashboardStudentsQueryRepository {

    private static final String SELECT_PROJECTION =
            """
            SELECT new com.fitmanager.dashboard.DashboardStudentRowProjection(
                s.id, s.name, s.email, m.active, u.status,
                rp.id, rp.title, rp.startsOn, rp.endsOn, rp.releasedAt
            )
            """;

    private static final String BASE_FROM_WHERE =
            """
            FROM Student s
            JOIN UserAcademyMembership m
              ON m.id = s.membershipId
             AND m.academy.id = :academyId
             AND m.role = :studentRole
            JOIN m.user u
            LEFT JOIN WorkoutPlan rp
              ON rp.academyId = :academyId
             AND rp.studentId = s.id
             AND rp.status = :releasedStatus
            WHERE s.academyId = :academyId
            """;

    private static final String ORDER_BY_NAME = " ORDER BY LOWER(s.name) ASC, s.id ASC";

    private static final String COUNT_BY_STATUS_JPQL =
            """
            SELECT new com.fitmanager.dashboard.DashboardPlanStatusCountProjection(
                wp.studentId, wp.status, COUNT(wp.id)
            )
            FROM WorkoutPlan wp
            WHERE wp.academyId = :academyId
              AND wp.studentId IN :studentIds
              AND wp.status IN :statuses
            GROUP BY wp.studentId, wp.status
            """;

    private final EntityManager entityManager;

    DashboardStudentsQueryRepository(EntityManager entityManager) {
        this.entityManager = Objects.requireNonNull(entityManager, "entityManager não pode ser nulo.");
    }

    Page<DashboardStudentRowProjection> searchStudents(
            UUID academyId, DashboardStudentsQuery query) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");

        StringBuilder fromWhere = new StringBuilder(BASE_FROM_WHERE);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("academyId", academyId);
        params.put("studentRole", MembershipRole.STUDENT);
        params.put("releasedStatus", WorkoutPlanStatus.RELEASED);

        if (query.q() != null) {
            fromWhere.append(
                    " AND (LOWER(s.name) LIKE :qPattern ESCAPE '\\'"
                            + " OR LOWER(s.email) LIKE :qPattern ESCAPE '\\'"
                            + " OR LOWER(rp.title) LIKE :qPattern ESCAPE '\\')");
            params.put("qPattern", "%" + escapeLike(query.q().toLowerCase(Locale.ROOT)) + "%");
        }
        if (query.active() != null) {
            fromWhere.append(" AND m.active = :active");
            params.put("active", query.active());
        }
        if (query.planState() != null) {
            switch (query.planState()) {
                case WITH_RELEASED -> fromWhere.append(" AND rp.id IS NOT NULL");
                case WITHOUT_RELEASED -> fromWhere.append(" AND rp.id IS NULL");
                case WITH_DRAFT -> {
                    fromWhere.append(
                            " AND EXISTS (SELECT 1 FROM WorkoutPlan dp"
                                    + " WHERE dp.academyId = :academyId"
                                    + " AND dp.studentId = s.id"
                                    + " AND dp.status = :draftStatus)");
                    params.put("draftStatus", WorkoutPlanStatus.DRAFT);
                }
            }
        }

        Pageable pageable = PageRequest.of(query.page(), query.size());
        long offset = pageable.getOffset();
        if (offset > Integer.MAX_VALUE) {
            return new PageImpl<>(List.of(), pageable, executeCount(fromWhere, params));
        }

        TypedQuery<DashboardStudentRowProjection> contentQuery =
                entityManager.createQuery(
                        SELECT_PROJECTION + fromWhere + ORDER_BY_NAME,
                        DashboardStudentRowProjection.class);
        bindParams(contentQuery, params);
        contentQuery.setFirstResult((int) offset);
        contentQuery.setMaxResults(pageable.getPageSize());
        List<DashboardStudentRowProjection> content = contentQuery.getResultList();

        return PageableExecutionUtils.getPage(
                content, pageable, () -> executeCount(fromWhere, params));
    }

    List<DashboardPlanStatusCountProjection> countPlansByStudentIdsAndStatuses(
            UUID academyId, Collection<UUID> studentIds) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        if (studentIds == null || studentIds.isEmpty()) {
            return List.of();
        }
        TypedQuery<DashboardPlanStatusCountProjection> query =
                entityManager.createQuery(
                        COUNT_BY_STATUS_JPQL, DashboardPlanStatusCountProjection.class);
        query.setParameter("academyId", academyId);
        query.setParameter("studentIds", studentIds);
        query.setParameter(
                "statuses", List.of(WorkoutPlanStatus.DRAFT, WorkoutPlanStatus.ARCHIVED));
        return query.getResultList();
    }

    private long executeCount(StringBuilder fromWhere, Map<String, Object> params) {
        TypedQuery<Long> countQuery =
                entityManager.createQuery("SELECT COUNT(s.id) " + fromWhere, Long.class);
        bindParams(countQuery, params);
        return countQuery.getSingleResult();
    }

    private static void bindParams(TypedQuery<?> query, Map<String, Object> params) {
        params.forEach(query::setParameter);
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

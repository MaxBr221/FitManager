package com.fitmanager.student;

import com.fitmanager.common.tenancy.MembershipRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

/**
 * Implementação JPQL tipada para consultas unitárias e pesquisas paginadas de alunos no escopo da
 * academia, compartilhando a projeção segura e evitando parâmetros nulos não tipados no PostgreSQL.
 */
class StudentRepositoryImpl implements StudentRepositoryCustom {

    private static final String SELECT_RESPONSE_PROJECTION =
            "SELECT new com.fitmanager.student.StudentResponse("
                    + "s.id, s.membershipId, s.userId, s.academyId, "
                    + "s.name, s.email, s.phone, s.trainingGoal, "
                    + "s.experienceLevel, s.availability, s.observations, "
                    + "m.active, u.status, "
                    + "s.createdAt, s.updatedAt, m.deactivatedAt) ";

    private static final String SELECT_COMMON_PROFILE_FIELDS =
            "s.id, s.membershipId, s.userId, a.id, a.name, a.active, "
                    + "s.name, s.email, s.phone, s.createdAt, s.updatedAt, "
                    + "m.active, u.status, m.createdAt, m.updatedAt, m.deactivatedAt, "
                    + "s.trainingGoal, s.experienceLevel, s.availability";

    private static final String SELECT_PROFILE_PROJECTION =
            "SELECT new com.fitmanager.student.StudentProfileRow("
                    + SELECT_COMMON_PROFILE_FIELDS
                    + ", s.observations) ";

    private static final String SELECT_SELF_PROJECTION =
            "SELECT new com.fitmanager.student.StudentSelfRow("
                    + SELECT_COMMON_PROFILE_FIELDS
                    + ") ";

    private static final String SELECT_COUNT = "SELECT COUNT(s.id) ";

    private static final String ORDER_BY_NAME =
            " ORDER BY LOWER(s.name) ASC, s.name ASC, s.id ASC";

    private final EntityManager entityManager;

    private enum ScopedLookupKey {
        STUDENT_ID("s.id"),
        USER_ID("s.userId");

        private final String jpqlField;

        ScopedLookupKey(String jpqlField) {
            this.jpqlField = jpqlField;
        }
    }

    StudentRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<StudentResponse> findResponseByIdAndAcademyIdAndRole(
            UUID studentId, UUID academyId, MembershipRole role) {
        return findSingleByScopedIdAndRole(
                SELECT_RESPONSE_PROJECTION,
                false,
                StudentResponse.class,
                ScopedLookupKey.STUDENT_ID,
                studentId,
                academyId,
                role);
    }

    @Override
    public Optional<StudentProfileRow> findProfileByIdAndAcademyIdAndRole(
            UUID studentId, UUID academyId, MembershipRole role) {
        return findSingleByScopedIdAndRole(
                SELECT_PROFILE_PROJECTION,
                true,
                StudentProfileRow.class,
                ScopedLookupKey.STUDENT_ID,
                studentId,
                academyId,
                role);
    }

    @Override
    public Optional<StudentSelfRow> findSelfByUserIdAndAcademyIdAndRole(
            UUID userId, UUID academyId, MembershipRole role) {
        return findSingleByScopedIdAndRole(
                SELECT_SELF_PROJECTION,
                true,
                StudentSelfRow.class,
                ScopedLookupKey.USER_ID,
                userId,
                academyId,
                role);
    }

    private <T> Optional<T> findSingleByScopedIdAndRole(
            String selectProjection,
            boolean includeAcademyJoin,
            Class<T> resultType,
            ScopedLookupKey lookupKey,
            UUID targetId,
            UUID academyId,
            MembershipRole role) {
        Objects.requireNonNull(targetId, "Identificador de busca não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(role, "role não pode ser nulo.");

        StringBuilder fromWhere = new StringBuilder();
        Map<String, Object> params = new LinkedHashMap<>();
        appendBaseFromWhere(fromWhere, params, academyId, role, includeAcademyJoin);
        fromWhere.append(" AND ").append(lookupKey.jpqlField).append(" = :targetId");
        params.put("targetId", targetId);

        TypedQuery<T> query = entityManager.createQuery(selectProjection + fromWhere, resultType);
        applyParameters(query, params);
        query.setMaxResults(1);
        return query.getResultList().stream().findFirst();
    }

    @Override
    public Page<StudentResponse> searchResponses(
            UUID academyId, MembershipRole role, StudentSearchQuery criteria) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(role, "role não pode ser nulo.");
        Objects.requireNonNull(criteria, "criteria não pode ser nulo.");

        StringBuilder fromWhere = new StringBuilder();
        Map<String, Object> params = new LinkedHashMap<>();
        appendBaseFromWhere(fromWhere, params, academyId, role, false);
        appendSearchFilters(fromWhere, params, criteria);

        Pageable pageable = PageRequest.of(criteria.page(), criteria.size());
        long offset = pageable.getOffset();
        if (offset > Integer.MAX_VALUE) {
            return new PageImpl<>(List.of(), pageable, executeCount(fromWhere, params));
        }

        TypedQuery<StudentResponse> dataQuery =
                entityManager.createQuery(
                        SELECT_RESPONSE_PROJECTION + fromWhere + ORDER_BY_NAME,
                        StudentResponse.class);
        applyParameters(dataQuery, params);
        dataQuery.setFirstResult((int) offset);
        dataQuery.setMaxResults(pageable.getPageSize());

        List<StudentResponse> content = dataQuery.getResultList();
        return PageableExecutionUtils.getPage(
                content, pageable, () -> executeCount(fromWhere, params));
    }

    private long executeCount(StringBuilder fromWhere, Map<String, Object> params) {
        TypedQuery<Long> countQuery =
                entityManager.createQuery(SELECT_COUNT + fromWhere, Long.class);
        applyParameters(countQuery, params);
        return countQuery.getSingleResult();
    }

    private static void appendBaseFromWhere(
            StringBuilder jpql,
            Map<String, Object> params,
            UUID academyId,
            MembershipRole role,
            boolean includeAcademyJoin) {
        jpql.append("FROM Student s ")
                .append("JOIN UserAcademyMembership m ON m.id = s.membershipId ")
                .append("JOIN m.user u ");
        if (includeAcademyJoin) {
            jpql.append("JOIN m.academy a ");
        }
        jpql.append("WHERE s.academyId = :academyId ")
                .append("AND m.academy.id = :academyId ")
                .append("AND m.role = :role");
        params.put("academyId", academyId);
        params.put("role", role);
    }

    private static void appendSearchFilters(
            StringBuilder jpql, Map<String, Object> params, StudentSearchQuery criteria) {
        if (criteria.searchTerm() != null) {
            jpql.append(
                    " AND (LOWER(s.name) LIKE :searchPattern ESCAPE '!' "
                            + "OR LOWER(s.email) LIKE :searchPattern ESCAPE '!')");
            params.put("searchPattern", toEscapedContainsPattern(criteria.searchTerm()));
        }
        if (criteria.active() != null) {
            jpql.append(" AND m.active = :active");
            params.put("active", criteria.active());
        }
        if (criteria.userStatus() != null) {
            jpql.append(" AND u.status = :userStatus");
            params.put("userStatus", criteria.userStatus());
        }
    }

    private static void applyParameters(TypedQuery<?> query, Map<String, Object> params) {
        params.forEach(query::setParameter);
    }

    private static String toEscapedContainsPattern(String searchTerm) {
        String escaped =
                searchTerm
                        .toLowerCase(Locale.ROOT)
                        .replace("!", "!!")
                        .replace("%", "!%")
                        .replace("_", "!_");
        return "%" + escaped + "%";
    }
}

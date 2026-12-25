package com.fitmanager.assessment;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Implementação JPQL dinâmica e tipada para histórico e série temporal de avaliações (AVA-04, AVA-05). */
public class AssessmentRepositoryImpl implements AssessmentRepositoryCustom {

    @PersistenceContext private EntityManager entityManager;

    @Override
    public Page<Assessment> findPageByStudentAndAcademy(
            UUID studentId, UUID academyId, AssessmentHistoryQuery query) {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");

        Map<String, Object> params = new LinkedHashMap<>();
        String whereClause = buildWhereClause(studentId, academyId, query.from(), query.to(), params);

        TypedQuery<Long> countQuery =
                entityManager.createQuery(
                        "SELECT COUNT(a) FROM Assessment a WHERE " + whereClause, Long.class);
        params.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();

        PageRequest pageable = PageRequest.of(query.page(), query.size());
        if (total == 0 || query.offset() >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }

        TypedQuery<Assessment> dataQuery =
                entityManager.createQuery(
                        "SELECT a FROM Assessment a WHERE "
                                + whereClause
                                + " ORDER BY a.assessedOn DESC, a.createdAt DESC, a.id DESC",
                        Assessment.class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult(query.offset());
        dataQuery.setMaxResults(query.size());

        return new PageImpl<>(dataQuery.getResultList(), pageable, total);
    }

    @Override
    public List<Assessment> findRecentChronologicalByStudentAndAcademy(
            UUID studentId, UUID academyId, LocalDate from, LocalDate to, int maxPoints) {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        if (maxPoints < 1) {
            throw new IllegalArgumentException("maxPoints deve ser maior ou igual a 1.");
        }

        Map<String, Object> params = new LinkedHashMap<>();
        String whereClause = buildWhereClause(studentId, academyId, from, to, params);

        TypedQuery<Assessment> dataQuery =
                entityManager.createQuery(
                        "SELECT a FROM Assessment a WHERE "
                                + whereClause
                                + " ORDER BY a.assessedOn DESC, a.createdAt DESC, a.id DESC",
                        Assessment.class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setMaxResults(maxPoints);

        List<Assessment> results = new ArrayList<>(dataQuery.getResultList());
        Collections.reverse(results);
        return results;
    }

    private static String buildWhereClause(
            UUID studentId,
            UUID academyId,
            LocalDate from,
            LocalDate to,
            Map<String, Object> params) {
        List<String> conditions = new ArrayList<>();
        conditions.add("a.studentId = :studentId");
        params.put("studentId", studentId);
        conditions.add("a.academyId = :academyId");
        params.put("academyId", academyId);

        if (from != null) {
            conditions.add("a.assessedOn >= :fromDate");
            params.put("fromDate", from);
        }
        if (to != null) {
            conditions.add("a.assessedOn <= :toDate");
            params.put("toDate", to);
        }
        return String.join(" AND ", conditions);
    }
}

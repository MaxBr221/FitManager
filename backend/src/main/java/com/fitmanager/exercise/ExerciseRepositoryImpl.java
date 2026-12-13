package com.fitmanager.exercise;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

/** Implementação customizada de pesquisa paginada e filtragem multi-academia do catálogo. */
class ExerciseRepositoryImpl implements ExerciseRepositoryCustom {

    private static final char LIKE_ESCAPE_CHAR = '!';

    private final EntityManager entityManager;

    ExerciseRepositoryImpl(EntityManager entityManager) {
        this.entityManager =
                Objects.requireNonNull(entityManager, "entityManager não pode ser nulo.");
    }

    @Override
    public Page<Exercise> searchActiveCatalog(UUID academyId, ExerciseCatalogQuery query) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        ExerciseCatalogQuery effectiveQuery =
                query == null ? ExerciseCatalogQuery.defaults() : query;
        Pageable pageable = effectiveQuery.toPageable();
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        long offset = pageable.getOffset();
        if (offset > Integer.MAX_VALUE) {
            long total = countMatching(cb, academyId, effectiveQuery);
            return new PageImpl<>(List.of(), pageable, total);
        }

        CriteriaQuery<Exercise> cq = cb.createQuery(Exercise.class);
        Root<Exercise> root = cq.from(Exercise.class);

        List<Predicate> predicates = buildPredicates(cb, root, academyId, effectiveQuery);
        cq.where(predicates.toArray(Predicate[]::new));
        cq.orderBy(
                cb.asc(cb.lower(root.get("name"))),
                cb.asc(root.get("name")),
                cb.asc(root.get("id")));

        TypedQuery<Exercise> typedQuery = entityManager.createQuery(cq);
        typedQuery.setFirstResult((int) offset);
        typedQuery.setMaxResults(pageable.getPageSize());

        List<Exercise> content = typedQuery.getResultList();
        return PageableExecutionUtils.getPage(
                content, pageable, () -> countMatching(cb, academyId, effectiveQuery));
    }

    static String toEscapedContainsPattern(String normalizedQuery) {
        if (normalizedQuery == null) {
            return null;
        }
        String escaped =
                normalizedQuery
                        .toLowerCase(Locale.ROOT)
                        .replace("!", "!!")
                        .replace("%", "!%")
                        .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private long countMatching(CriteriaBuilder cb, UUID academyId, ExerciseCatalogQuery query) {
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Exercise> countRoot = countQuery.from(Exercise.class);
        List<Predicate> predicates = buildPredicates(cb, countRoot, academyId, query);
        countQuery.select(cb.count(countRoot)).where(predicates.toArray(Predicate[]::new));
        return entityManager.createQuery(countQuery).getSingleResult();
    }

    private List<Predicate> buildPredicates(
            CriteriaBuilder cb,
            Root<Exercise> root,
            UUID academyId,
            ExerciseCatalogQuery query) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.isTrue(root.get("active")));
        predicates.add(buildOriginPredicate(cb, root, academyId, query.origin()));

        if (query.muscleGroup() != null) {
            predicates.add(cb.equal(root.get("muscleGroup"), query.muscleGroup()));
        }
        if (query.equipment() != null) {
            predicates.add(cb.equal(root.get("equipment"), query.equipment()));
        }
        String pattern = toEscapedContainsPattern(query.q());
        if (pattern != null) {
            predicates.add(cb.like(cb.lower(root.get("name")), pattern, LIKE_ESCAPE_CHAR));
        }
        return predicates;
    }

    private Predicate buildOriginPredicate(
            CriteriaBuilder cb,
            Root<Exercise> root,
            UUID academyId,
            ExerciseOriginFilter origin) {
        return switch (origin) {
            case ALL ->
                    cb.or(
                            cb.isNull(root.get("academyId")),
                            cb.equal(root.get("academyId"), academyId));
            case GLOBAL -> cb.isNull(root.get("academyId"));
            case CUSTOM -> cb.equal(root.get("academyId"), academyId);
        };
    }
}

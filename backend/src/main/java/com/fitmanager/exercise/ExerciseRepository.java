package com.fitmanager.exercise;

import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Exercícios Padrão globais e Personalizados por academia. */
public interface ExerciseRepository
        extends JpaRepository<Exercise, UUID>, ExerciseRepositoryCustom {

    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.id = :id
              AND (e.academyId IS NULL OR e.academyId = :academyId)
            """)
    Optional<Exercise> findReadableById(@Param("id") UUID id, @Param("academyId") UUID academyId);

    /**
     * Consulta interna em lote; chamadores devem usar {@link #findAllReadableByIdInAndAcademyId}
     * para tratar coleções vazias ou nulas com segurança.
     */
    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.id IN :ids
              AND (e.academyId IS NULL OR e.academyId = :academyId)
            """)
    List<Exercise> findAllReadableByIdsExact(
            @Param("ids") Collection<UUID> ids, @Param("academyId") UUID academyId);

    default List<Exercise> findAllReadableByIdInAndAcademyId(
            Collection<UUID> ids, UUID academyId) {
        if (academyId == null || ids == null || ids.isEmpty()) {
            return List.of();
        }
        return findAllReadableByIdsExact(ids, academyId);
    }

    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.id = :id
              AND e.academyId IS NOT NULL
              AND e.academyId = :academyId
            """)
    Optional<Exercise> findByIdAndAcademyId(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.id = :id
              AND e.academyId IS NOT NULL
              AND e.academyId = :academyId
            """)
    Optional<Exercise> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.academyId IS NULL OR e.academyId = :academyId
            ORDER BY LOWER(e.name) ASC, e.name ASC, e.id ASC
            """)
    List<Exercise> findAllVisibleByAcademyId(@Param("academyId") UUID academyId);

    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.academyId IS NULL
            ORDER BY LOWER(e.name) ASC, e.name ASC, e.id ASC
            """)
    List<Exercise> findAllGlobal();

    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.academyId IS NULL
              AND e.active = :active
            ORDER BY LOWER(e.name) ASC, e.name ASC, e.id ASC
            """)
    List<Exercise> findAllGlobalByActive(@Param("active") boolean active);

    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.id = :id
              AND e.academyId IS NULL
            """)
    Optional<Exercise> findGlobalById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT e
            FROM Exercise e
            WHERE e.id = :id
              AND e.academyId IS NULL
            """)
    Optional<Exercise> findGlobalByIdForUpdate(@Param("id") UUID id);

    @Query(
            """
            SELECT COUNT(e) > 0
            FROM Exercise e
            WHERE e.academyId IS NULL
              AND LOWER(e.name) = LOWER(:normalizedName)
            """)
    boolean existsGlobalByNormalizedNameExact(@Param("normalizedName") String normalizedName);

    @Query(
            """
            SELECT COUNT(e) > 0
            FROM Exercise e
            WHERE e.academyId IS NULL
              AND e.id <> :excludedId
              AND LOWER(e.name) = LOWER(:normalizedName)
            """)
    boolean existsGlobalByNormalizedNameAndIdNotExact(
            @Param("normalizedName") String normalizedName, @Param("excludedId") UUID excludedId);

    @Query(
            """
            SELECT COUNT(e)
            FROM Exercise e
            WHERE e.academyId = :academyId
              AND e.active = TRUE
            """)
    long countActiveCustomByAcademyId(@Param("academyId") UUID academyId);

    @Query(
            """
            SELECT COUNT(e) > 0
            FROM Exercise e
            WHERE e.academyId = :academyId
              AND LOWER(e.name) = LOWER(:normalizedName)
            """)
    boolean existsCustomByAcademyIdAndNormalizedNameExact(
            @Param("academyId") UUID academyId, @Param("normalizedName") String normalizedName);

    @Query(
            """
            SELECT COUNT(e) > 0
            FROM Exercise e
            WHERE e.academyId = :academyId
              AND e.id <> :excludedId
              AND LOWER(e.name) = LOWER(:normalizedName)
            """)
    boolean existsCustomByAcademyIdAndNormalizedNameAndIdNotExact(
            @Param("academyId") UUID academyId,
            @Param("normalizedName") String normalizedName,
            @Param("excludedId") UUID excludedId);

    default boolean existsGlobalByNormalizedName(String name) {
        String normalized = DomainText.normalizeOptional(name);
        return normalized != null && existsGlobalByNormalizedNameExact(normalized);
    }

    default boolean existsGlobalByNormalizedNameAndIdNot(String name, UUID excludedId) {
        if (excludedId == null) {
            return existsGlobalByNormalizedName(name);
        }
        String normalized = DomainText.normalizeOptional(name);
        return normalized != null
                && existsGlobalByNormalizedNameAndIdNotExact(normalized, excludedId);
    }

    default boolean existsCustomByAcademyIdAndNormalizedName(UUID academyId, String name) {
        if (academyId == null) {
            return false;
        }
        String normalized = DomainText.normalizeOptional(name);
        return normalized != null
                && existsCustomByAcademyIdAndNormalizedNameExact(academyId, normalized);
    }

    default boolean existsCustomByAcademyIdAndNormalizedNameAndIdNot(
            UUID academyId, String name, UUID excludedId) {
        if (academyId == null) {
            return false;
        }
        if (excludedId == null) {
            return existsCustomByAcademyIdAndNormalizedName(academyId, name);
        }
        String normalized = DomainText.normalizeOptional(name);
        return normalized != null
                && existsCustomByAcademyIdAndNormalizedNameAndIdNotExact(
                        academyId, normalized, excludedId);
    }
}

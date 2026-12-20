package com.fitmanager.execution;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para Séries Executadas de um Exercício Executado (ADR-0001). */
public interface ExecutedSetRepository extends JpaRepository<ExecutedSet, UUID> {

    Optional<ExecutedSet> findByIdAndAcademyId(UUID id, UUID academyId);

    Optional<ExecutedSet> findByIdAndExecutedExerciseIdAndAcademyId(
            UUID id, UUID executedExerciseId, UUID academyId);

    @Query(
            """
            SELECT es
            FROM ExecutedSet es
            WHERE es.executedExerciseId = :executedExerciseId
              AND es.academyId = :academyId
            ORDER BY es.setNumber ASC, es.id ASC
            """)
    List<ExecutedSet> findAllByExecutedExerciseIdAndAcademyId(
            @Param("executedExerciseId") UUID executedExerciseId,
            @Param("academyId") UUID academyId);

    /**
     * Consulta interna para buscar séries de múltiplos exercícios; chamadores devem usar {@link
     * #findAllByExecutedExerciseIdInAndAcademyId} para tratar coleções vazias ou nulas com
     * segurança.
     */
    @Query(
            """
            SELECT es
            FROM ExecutedSet es
            WHERE es.executedExerciseId IN :executedExerciseIds
              AND es.academyId = :academyId
            ORDER BY es.executedExerciseId ASC, es.setNumber ASC, es.id ASC
            """)
    List<ExecutedSet> findAllByExecutedExerciseIdsExact(
            @Param("executedExerciseIds") Collection<UUID> executedExerciseIds,
            @Param("academyId") UUID academyId);

    @Query(
            """
            SELECT COALESCE(MAX(es.setNumber), 0)
            FROM ExecutedSet es
            WHERE es.executedExerciseId = :executedExerciseId
              AND es.academyId = :academyId
            """)
    int findMaxSetNumberByExecutedExerciseIdAndAcademyId(
            @Param("executedExerciseId") UUID executedExerciseId,
            @Param("academyId") UUID academyId);

    void deleteAllByExecutedExerciseIdAndAcademyId(UUID executedExerciseId, UUID academyId);

    default List<ExecutedSet> findAllByExecutedExerciseIdInAndAcademyId(
            Collection<UUID> executedExerciseIds, UUID academyId) {
        if (academyId == null || executedExerciseIds == null || executedExerciseIds.isEmpty()) {
            return List.of();
        }
        return findAllByExecutedExerciseIdsExact(executedExerciseIds, academyId);
    }

    /**
     * Consulta interna em lote apenas para séries concluídas; chamadores devem usar {@link
     * #findAllCompletedByExecutedExerciseIdInAndAcademyId}.
     */
    @Query(
            """
            SELECT es
            FROM ExecutedSet es
            WHERE es.executedExerciseId IN :executedExerciseIds
              AND es.academyId = :academyId
              AND es.completed = true
            ORDER BY es.executedExerciseId ASC, es.setNumber ASC, es.id ASC
            """)
    List<ExecutedSet> findAllCompletedByExecutedExerciseIdsExact(
            @Param("executedExerciseIds") Collection<UUID> executedExerciseIds,
            @Param("academyId") UUID academyId);

    default List<ExecutedSet> findAllCompletedByExecutedExerciseIdInAndAcademyId(
            Collection<UUID> executedExerciseIds, UUID academyId) {
        if (academyId == null || executedExerciseIds == null || executedExerciseIds.isEmpty()) {
            return List.of();
        }
        return findAllCompletedByExecutedExerciseIdsExact(executedExerciseIds, academyId);
    }
}

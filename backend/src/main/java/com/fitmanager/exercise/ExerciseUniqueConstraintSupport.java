package com.fitmanager.exercise;

import com.fitmanager.common.persistence.UniqueConstraintSupport;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Utilitário interno para persistência e reconhecimento de violações concorrentes de índices únicos
 * de exercícios.
 */
final class ExerciseUniqueConstraintSupport {

    private ExerciseUniqueConstraintSupport() {}

    static Exercise saveAndFlushHandlingNameConflict(
            ExerciseRepository exerciseRepository,
            Exercise exercise,
            String indexName,
            String conflictMessage) {
        Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        return UniqueConstraintSupport.executeHandlingUniqueConflict(
                () -> exerciseRepository.saveAndFlush(exercise), indexName, conflictMessage);
    }

    static boolean isUniqueViolation(DataIntegrityViolationException ex, String indexName) {
        return UniqueConstraintSupport.isUniqueViolation(ex, indexName);
    }
}

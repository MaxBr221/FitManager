package com.fitmanager.exercise;

import com.fitmanager.common.exception.ConflictException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Utilitário interno para persistência e reconhecimento de violações concorrentes de índices únicos
 * de exercícios.
 */
final class ExerciseUniqueConstraintSupport {

    private static final String POSTGRES_UNIQUE_VIOLATION_SQL_STATE = "23505";

    private ExerciseUniqueConstraintSupport() {}

    static Exercise saveAndFlushHandlingNameConflict(
            ExerciseRepository exerciseRepository,
            Exercise exercise,
            String indexName,
            String conflictMessage) {
        Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
        Objects.requireNonNull(exercise, "exercise não pode ser nulo.");
        String validatedIndex = requireNonBlankIndex(indexName);
        Objects.requireNonNull(conflictMessage, "conflictMessage não pode ser nulo.");
        try {
            return exerciseRepository.saveAndFlush(exercise);
        } catch (DataIntegrityViolationException ex) {
            if (isUniqueViolation(ex, validatedIndex)) {
                throw new ConflictException(conflictMessage);
            }
            throw ex;
        }
    }

    static boolean isUniqueViolation(DataIntegrityViolationException ex, String indexName) {
        Objects.requireNonNull(ex, "ex não pode ser nulo.");
        String validatedIndex = requireNonBlankIndex(indexName);
        Throwable specific = ex.getMostSpecificCause();
        String target = validatedIndex.toLowerCase(Locale.ROOT);
        if (specific instanceof SQLException sqlEx) {
            return POSTGRES_UNIQUE_VIOLATION_SQL_STATE.equals(sqlEx.getSQLState())
                    && containsIgnoreCase(sqlEx.getMessage(), target);
        }
        return containsIgnoreCase(specific.getMessage(), target);
    }

    private static String requireNonBlankIndex(String indexName) {
        Objects.requireNonNull(indexName, "indexName não pode ser nulo.");
        if (indexName.isBlank()) {
            throw new IllegalArgumentException("indexName não pode ser em branco.");
        }
        return indexName;
    }

    private static boolean containsIgnoreCase(String value, String lowerTarget) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerTarget);
    }
}

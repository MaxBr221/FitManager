package com.fitmanager.common.persistence;

import com.fitmanager.common.exception.ConflictException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Utilitário compartilhado para reconhecer e traduzir violações concorrentes de índices/constraints
 * únicos no PostgreSQL ({@code SQLState 23505}).
 */
public final class UniqueConstraintSupport {

    private static final String POSTGRES_UNIQUE_VIOLATION_SQL_STATE = "23505";

    private UniqueConstraintSupport() {}

    public static <T> T executeHandlingUniqueConflict(
            Supplier<T> action, String indexName, String conflictMessage) {
        Objects.requireNonNull(action, "action não pode ser nulo.");
        String validatedIndex = requireNonBlankIndex(indexName);
        Objects.requireNonNull(conflictMessage, "conflictMessage não pode ser nulo.");
        try {
            return action.get();
        } catch (DataIntegrityViolationException ex) {
            if (isUniqueViolation(ex, validatedIndex)) {
                throw new ConflictException(conflictMessage);
            }
            throw ex;
        }
    }

    public static boolean isUniqueViolation(DataIntegrityViolationException ex, String indexName) {
        Objects.requireNonNull(ex, "ex não pode ser nulo.");
        String target = requireNonBlankIndex(indexName).toLowerCase(Locale.ROOT);
        Throwable specific = ex.getMostSpecificCause();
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

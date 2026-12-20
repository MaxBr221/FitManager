package com.fitmanager.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.ConflictException;
import java.sql.SQLException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

@Tag("unit")
class UniqueConstraintSupportTest {

    @Test
    void translatesMatchingUniqueViolationAndRethrowsOthers() {
        DataIntegrityViolationException matching =
                new DataIntegrityViolationException(
                        "dup",
                        new SQLException(
                                "ERROR: duplicate key value violates unique constraint"
                                        + " \"uq_workout_sessions_in_progress_student\"",
                                "23505"));

        assertThat(
                        UniqueConstraintSupport.isUniqueViolation(
                                matching, "uq_workout_sessions_in_progress_student"))
                .isTrue();
        assertThatThrownBy(
                        () ->
                                UniqueConstraintSupport.executeHandlingUniqueConflict(
                                        () -> {
                                            throw matching;
                                        },
                                        "uq_workout_sessions_in_progress_student",
                                        "Conflito ativo."))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Conflito ativo.");

        DataIntegrityViolationException fkViolation =
                new DataIntegrityViolationException(
                        "fk",
                        new SQLException(
                                "ERROR: violates foreign key constraint \"fk_other\"", "23503"));
        assertThat(
                        UniqueConstraintSupport.isUniqueViolation(
                                fkViolation, "uq_workout_sessions_in_progress_student"))
                .isFalse();
        assertThatThrownBy(
                        () ->
                                UniqueConstraintSupport.executeHandlingUniqueConflict(
                                        () -> {
                                            throw fkViolation;
                                        },
                                        "uq_workout_sessions_in_progress_student",
                                        "Conflito ativo."))
                .isSameAs(fkViolation);

        assertThatThrownBy(
                        () -> UniqueConstraintSupport.isUniqueViolation(matching, "   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

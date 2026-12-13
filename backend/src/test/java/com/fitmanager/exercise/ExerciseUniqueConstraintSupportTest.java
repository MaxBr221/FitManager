package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ConflictException;
import java.sql.SQLException;
import java.time.Instant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

@Tag("unit")
class ExerciseUniqueConstraintSupportTest {

    @Test
    void detectsPostgresUniqueViolationSafelyAndHandlesNullAndBlankGuards() {
        SQLException matchingSqlEx =
                new SQLException(
                        "ERROR: duplicate key value violates unique constraint"
                                + " \"UQ_EXERCISES_ACADEMY_NAME\"",
                        "23505");
        DataIntegrityViolationException matchingEx =
                new DataIntegrityViolationException("insert failed", matchingSqlEx);

        assertThat(
                        ExerciseUniqueConstraintSupport.isUniqueViolation(
                                matchingEx, "uq_exercises_academy_name"))
                .isTrue();
        assertThat(
                        ExerciseUniqueConstraintSupport.isUniqueViolation(
                                matchingEx, "uq_exercises_global_name"))
                .isFalse();

        SQLException otherSqlState =
                new SQLException("violates uq_exercises_academy_name check", "23514");
        assertThat(
                        ExerciseUniqueConstraintSupport.isUniqueViolation(
                                new DataIntegrityViolationException("check failed", otherSqlState),
                                "uq_exercises_academy_name"))
                .isFalse();

        SQLException nullFieldsSqlEx = new SQLException((String) null, (String) null);
        assertThat(
                        ExerciseUniqueConstraintSupport.isUniqueViolation(
                                new DataIntegrityViolationException("msg", nullFieldsSqlEx),
                                "uq_exercises_academy_name"))
                .isFalse();

        DataIntegrityViolationException genericCauseEx =
                new DataIntegrityViolationException(
                        "duplicate key",
                        new IllegalStateException("constraint uq_exercises_academy_name"));
        assertThat(
                        ExerciseUniqueConstraintSupport.isUniqueViolation(
                                genericCauseEx, "uq_exercises_academy_name"))
                .isTrue();

        assertThatThrownBy(
                        () ->
                                ExerciseUniqueConstraintSupport.isUniqueViolation(
                                        null, "uq_exercises_academy_name"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ExerciseUniqueConstraintSupport.isUniqueViolation(matchingEx, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ExerciseUniqueConstraintSupport.isUniqueViolation(matchingEx, "  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void savesAndTranslatesMatchingUniqueIndexViolationToConflictException() {
        ExerciseRepository repository = mock(ExerciseRepository.class);
        Exercise exercise =
                Exercise.createGlobal(
                        "Supino Teste",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        Instant.parse("2026-12-13T11:30:00Z"));

        when(repository.saveAndFlush(exercise)).thenReturn(exercise);
        assertThat(
                        ExerciseUniqueConstraintSupport.saveAndFlushHandlingNameConflict(
                                repository,
                                exercise,
                                "uq_exercises_global_name",
                                "Conflito global."))
                .isSameAs(exercise);

        when(repository.saveAndFlush(exercise))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "dup",
                                new SQLException(
                                        "violates unique constraint \"uq_exercises_global_name\"",
                                        "23505")));
        assertThatThrownBy(
                        () ->
                                ExerciseUniqueConstraintSupport.saveAndFlushHandlingNameConflict(
                                        repository,
                                        exercise,
                                        "uq_exercises_global_name",
                                        "Conflito global."))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Conflito global.");
    }
}

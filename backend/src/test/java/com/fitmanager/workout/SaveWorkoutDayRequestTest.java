package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class SaveWorkoutDayRequestTest {

    @Test
    void normalizesOptionalWhitespacePreservingControlCharsAndNullBytesForDomainValidation() {
        SaveWorkoutDayRequest request =
                new SaveWorkoutDayRequest(
                        "  A  ", "  Peito e Tríceps  ", "  Descanso curto\n  Cadência 3-1-1  ");

        assertThat(request.divisionCode()).isEqualTo("A");
        assertThat(request.title()).isEqualTo("Peito e Tríceps");
        assertThat(request.notes()).isEqualTo("Descanso curto\n  Cadência 3-1-1");
        assertThat(request.toCommand())
                .isEqualTo(
                        new SaveWorkoutDayCommand(
                                "A", "Peito e Tríceps", "Descanso curto\n  Cadência 3-1-1"));

        SaveWorkoutDayRequest withControlCharsAndBlanks =
                new SaveWorkoutDayRequest("   \t   ", " Treino\nA ", "   \n   ");
        assertThat(withControlCharsAndBlanks.divisionCode()).isEqualTo("\t");
        assertThat(withControlCharsAndBlanks.title()).isEqualTo("Treino\nA");
        assertThat(withControlCharsAndBlanks.notes()).isNull();

        SaveWorkoutDayRequest withSpacesOnlyCode =
                new SaveWorkoutDayRequest("     ", "Treino A", null);
        assertThat(withSpacesOnlyCode.divisionCode()).isNull();

        SaveWorkoutDayRequest withNullBytes =
                new SaveWorkoutDayRequest(" A\u0000 ", " Treino\u0000 ", " Obs\u0000 ");
        assertThat(withNullBytes.divisionCode()).isEqualTo("A\u0000");
        assertThat(withNullBytes.title()).isEqualTo("Treino\u0000");
        assertThat(withNullBytes.notes()).isEqualTo("Obs\u0000");
    }

    @Test
    void validatesNotBlankTitleAndMaxLengthConstraints() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            Set<ConstraintViolation<SaveWorkoutDayRequest>> blankTitleViolations =
                    validator.validate(new SaveWorkoutDayRequest("A", "   ", null));
            assertThat(blankTitleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("title");

            Set<ConstraintViolation<SaveWorkoutDayRequest>> nullTitleViolations =
                    validator.validate(new SaveWorkoutDayRequest(null, null, null));
            assertThat(nullTitleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("title");

            Set<ConstraintViolation<SaveWorkoutDayRequest>> maxLengthViolations =
                    validator.validate(
                            new SaveWorkoutDayRequest(
                                    "a".repeat(WorkoutDay.MAX_DIVISION_CODE_LENGTH + 1),
                                    "b".repeat(WorkoutDay.MAX_TITLE_LENGTH + 1),
                                    "c".repeat(WorkoutDay.MAX_NOTES_LENGTH + 1)));
            assertThat(maxLengthViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("divisionCode", "title", "notes");

            Set<ConstraintViolation<SaveWorkoutDayRequest>> boundaryValidViolations =
                    validator.validate(
                            new SaveWorkoutDayRequest(
                                    "a".repeat(WorkoutDay.MAX_DIVISION_CODE_LENGTH),
                                    "b".repeat(WorkoutDay.MAX_TITLE_LENGTH),
                                    "c".repeat(WorkoutDay.MAX_NOTES_LENGTH)));
            assertThat(boundaryValidViolations).isEmpty();
        }
    }
}

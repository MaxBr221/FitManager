package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class SavePrescribedExerciseRequestTest {

    @Test
    void normalizesOptionalWhitespacePreservingControlCharsAndNullBytesForDomainValidation() {
        UUID exerciseId = UUID.randomUUID();

        SavePrescribedExerciseRequest request =
                new SavePrescribedExerciseRequest(
                        exerciseId,
                        4,
                        "  8-12  ",
                        new BigDecimal("42.5"),
                        90,
                        "  Subida controlada\n  Segurar 1s no pico  ");

        assertThat(request.exerciseId()).isEqualTo(exerciseId);
        assertThat(request.sets()).isEqualTo(4);
        assertThat(request.reps()).isEqualTo("8-12");
        assertThat(request.suggestedLoadKg()).isEqualByComparingTo("42.5");
        assertThat(request.restSeconds()).isEqualTo(90);
        assertThat(request.notes()).isEqualTo("Subida controlada\n  Segurar 1s no pico");
        assertThat(request.toCommand())
                .isEqualTo(
                        new SavePrescribedExerciseCommand(
                                exerciseId,
                                4,
                                "8-12",
                                new BigDecimal("42.5"),
                                90,
                                "Subida controlada\n  Segurar 1s no pico"));

        SavePrescribedExerciseRequest withControlCharsAndBlanks =
                new SavePrescribedExerciseRequest(
                        exerciseId, 3, " 10\n12 ", null, null, "   \n   ");
        assertThat(withControlCharsAndBlanks.reps()).isEqualTo("10\n12");
        assertThat(withControlCharsAndBlanks.notes()).isNull();

        SavePrescribedExerciseRequest withNullBytes =
                new SavePrescribedExerciseRequest(
                        exerciseId, 3, " 10\u0000 ", null, null, " Obs\u0000 ");
        assertThat(withNullBytes.reps()).isEqualTo("10\u0000");
        assertThat(withNullBytes.notes()).isEqualTo("Obs\u0000");

        SavePrescribedExerciseRequest withPosition =
                new SavePrescribedExerciseRequest(
                        exerciseId, 2, 4, "8-12", new BigDecimal("42.5"), 90, "Observação");
        assertThat(withPosition.position()).isEqualTo(2);
        assertThat(withPosition.toCommand())
                .isEqualTo(
                        new SavePrescribedExerciseCommand(
                                exerciseId,
                                2,
                                4,
                                "8-12",
                                new BigDecimal("42.5"),
                                90,
                                "Observação"));
    }

    @Test
    void validatesRequiredNumericRangesPrecisionAndLengthConstraints() {
        UUID exerciseId = UUID.randomUUID();

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            Set<ConstraintViolation<SavePrescribedExerciseRequest>> missingRequiredViolations =
                    validator.validate(
                            new SavePrescribedExerciseRequest(null, null, "   ", null, null, null));
            assertThat(missingRequiredViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("exerciseId", "sets", "reps");

            Set<ConstraintViolation<SavePrescribedExerciseRequest>> belowMinViolations =
                    validator.validate(
                            new SavePrescribedExerciseRequest(
                                    exerciseId,
                                    0,
                                    0,
                                    "10",
                                    new BigDecimal("-0.01"),
                                    -1,
                                    null));
            assertThat(belowMinViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder(
                            "position", "sets", "suggestedLoadKg", "restSeconds");

            Set<ConstraintViolation<SavePrescribedExerciseRequest>> aboveMaxViolations =
                    validator.validate(
                            new SavePrescribedExerciseRequest(
                                    exerciseId,
                                    PrescribedExercise.MAX_SETS + 1,
                                    "r".repeat(PrescribedExercise.MAX_REPS_LENGTH + 1),
                                    new BigDecimal("10000.00"),
                                    PrescribedExercise.MAX_REST_SECONDS + 1,
                                    "n".repeat(PrescribedExercise.MAX_NOTES_LENGTH + 1)));
            assertThat(aboveMaxViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsOnly(
                            "sets", "reps", "suggestedLoadKg", "restSeconds", "notes");

            Set<ConstraintViolation<SavePrescribedExerciseRequest>> scaleViolations =
                    validator.validate(
                            new SavePrescribedExerciseRequest(
                                    exerciseId, 3, "10", new BigDecimal("25.125"), 60, null));
            assertThat(scaleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("suggestedLoadKg");

            Set<ConstraintViolation<SavePrescribedExerciseRequest>> boundaryValidViolations =
                    validator.validate(
                            new SavePrescribedExerciseRequest(
                                    exerciseId,
                                    PrescribedExercise.MAX_SETS,
                                    "r".repeat(PrescribedExercise.MAX_REPS_LENGTH),
                                    PrescribedExercise.MAX_SUGGESTED_LOAD_KG,
                                    PrescribedExercise.MAX_REST_SECONDS,
                                    "n".repeat(PrescribedExercise.MAX_NOTES_LENGTH)));
            assertThat(boundaryValidViolations).isEmpty();
        }
    }
}

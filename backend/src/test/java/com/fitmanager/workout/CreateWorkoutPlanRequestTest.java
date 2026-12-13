package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class CreateWorkoutPlanRequestTest {

    @Test
    void normalizesOptionalWhitespacePreservingControlCharsAndNullBytesForDomainValidation() {
        LocalDate startsOn = LocalDate.of(2026, 12, 15);
        LocalDate endsOn = LocalDate.of(2027, 2, 15);

        CreateWorkoutPlanRequest request =
                new CreateWorkoutPlanRequest(
                        "  Hipertrofia AB  ",
                        "  Ganho de massa muscular  ",
                        "  Linha 1\n  Linha 2  ",
                        startsOn,
                        endsOn);

        assertThat(request.title()).isEqualTo("Hipertrofia AB");
        assertThat(request.goal()).isEqualTo("Ganho de massa muscular");
        assertThat(request.notes()).isEqualTo("Linha 1\n  Linha 2");
        assertThat(request.startsOn()).isEqualTo(startsOn);
        assertThat(request.endsOn()).isEqualTo(endsOn);
        assertThat(request.toCommand())
                .isEqualTo(
                        new CreateWorkoutPlanCommand(
                                "Hipertrofia AB",
                                "Ganho de massa muscular",
                                "Linha 1\n  Linha 2",
                                startsOn,
                                endsOn));

        CreateWorkoutPlanRequest withControlCharsAndBlanks =
                new CreateWorkoutPlanRequest(
                        " Treino\nAB ",
                        "   \t   ",
                        "   \n   ",
                        null,
                        null);

        assertThat(withControlCharsAndBlanks.title()).isEqualTo("Treino\nAB");
        assertThat(withControlCharsAndBlanks.goal()).isEqualTo("\t");
        assertThat(withControlCharsAndBlanks.notes()).isNull();

        CreateWorkoutPlanRequest withSpacesOnlyGoal =
                new CreateWorkoutPlanRequest("Treino A", "     ", null, null, null);
        assertThat(withSpacesOnlyGoal.goal()).isNull();

        CreateWorkoutPlanRequest withNullBytes =
                new CreateWorkoutPlanRequest(
                        " Treino\u0000 ",
                        " Meta\u0000 ",
                        " Obs\u0000 ",
                        null,
                        null);

        assertThat(withNullBytes.title()).isEqualTo("Treino\u0000");
        assertThat(withNullBytes.goal()).isEqualTo("Meta\u0000");
        assertThat(withNullBytes.notes()).isEqualTo("Obs\u0000");
    }

    @Test
    void validatesNotBlankTitleAndMaxLengthConstraints() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            Set<ConstraintViolation<CreateWorkoutPlanRequest>> blankTitleViolations =
                    validator.validate(new CreateWorkoutPlanRequest("   ", null, null, null, null));
            assertThat(blankTitleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("title");

            Set<ConstraintViolation<CreateWorkoutPlanRequest>> nullTitleViolations =
                    validator.validate(new CreateWorkoutPlanRequest(null, null, null, null, null));
            assertThat(nullTitleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("title");

            Set<ConstraintViolation<CreateWorkoutPlanRequest>> maxLengthViolations =
                    validator.validate(
                            new CreateWorkoutPlanRequest(
                                    "a".repeat(WorkoutPlan.MAX_TITLE_LENGTH + 1),
                                    "b".repeat(WorkoutPlan.MAX_GOAL_LENGTH + 1),
                                    "c".repeat(WorkoutPlan.MAX_NOTES_LENGTH + 1),
                                    null,
                                    null));
            assertThat(maxLengthViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("title", "goal", "notes");

            Set<ConstraintViolation<CreateWorkoutPlanRequest>> boundaryValidViolations =
                    validator.validate(
                            new CreateWorkoutPlanRequest(
                                    "a".repeat(WorkoutPlan.MAX_TITLE_LENGTH),
                                    "b".repeat(WorkoutPlan.MAX_GOAL_LENGTH),
                                    "c".repeat(WorkoutPlan.MAX_NOTES_LENGTH),
                                    LocalDate.of(2026, 12, 15),
                                    LocalDate.of(2026, 12, 15)));
            assertThat(boundaryValidViolations).isEmpty();
        }
    }
}

package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class DuplicateWorkoutPlanRequestTest {

    @Test
    void normalizesOptionalOverridesPreservingControlCharsAndProvidingEmptyCommand() {
        UUID targetStudentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        LocalDate startsOn = LocalDate.of(2027, 1, 10);
        LocalDate endsOn = LocalDate.of(2027, 3, 10);

        DuplicateWorkoutPlanRequest request =
                new DuplicateWorkoutPlanRequest(
                        targetStudentId,
                        "  Hipertrofia Q1  ",
                        "  Ganho de força  ",
                        "  Observação 1\n  Observação 2  ",
                        startsOn,
                        endsOn);

        assertThat(request.targetStudentId()).isEqualTo(targetStudentId);
        assertThat(request.title()).isEqualTo("Hipertrofia Q1");
        assertThat(request.goal()).isEqualTo("Ganho de força");
        assertThat(request.notes()).isEqualTo("Observação 1\n  Observação 2");
        assertThat(request.startsOn()).isEqualTo(startsOn);
        assertThat(request.endsOn()).isEqualTo(endsOn);
        assertThat(request.toCommand())
                .isEqualTo(
                        new DuplicateWorkoutPlanCommand(
                                targetStudentId,
                                "Hipertrofia Q1",
                                "Ganho de força",
                                "Observação 1\n  Observação 2",
                                startsOn,
                                endsOn));

        DuplicateWorkoutPlanRequest withNullsAndBlanks =
                new DuplicateWorkoutPlanRequest(null, null, "   ", "  \n  ", null, null);
        assertThat(withNullsAndBlanks.title()).isNull();
        assertThat(withNullsAndBlanks.goal()).isNull();
        assertThat(withNullsAndBlanks.notes()).isNull();

        DuplicateWorkoutPlanRequest withExplicitBlankTitle =
                new DuplicateWorkoutPlanRequest(null, "   ", null, null, null, null);
        assertThat(withExplicitBlankTitle.title()).isEmpty();

        DuplicateWorkoutPlanRequest withControlChars =
                new DuplicateWorkoutPlanRequest(
                        null, " Treino\nCopia ", " Meta\u0000 ", " Obs\u0000 ", null, null);
        assertThat(withControlChars.title()).isEqualTo("Treino\nCopia");
        assertThat(withControlChars.goal()).isEqualTo("Meta\u0000");
        assertThat(withControlChars.notes()).isEqualTo("Obs\u0000");

        assertThat(DuplicateWorkoutPlanCommand.empty())
                .isEqualTo(new DuplicateWorkoutPlanCommand(null, null, null, null, null, null));
    }

    @Test
    void allowsNullTitleWhileRejectingExplicitBlankTitleAndMaxLengthViolations() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(
                            validator.validate(
                                    new DuplicateWorkoutPlanRequest(
                                            null, null, null, null, null, null)))
                    .isEmpty();

            // Quebras de linha com conteúdo passam Bean Validation para validação no domínio (422)
            assertThat(
                            validator.validate(
                                    new DuplicateWorkoutPlanRequest(
                                            null, "Treino\nCopia", null, null, null, null)))
                    .isEmpty();

            Set<ConstraintViolation<DuplicateWorkoutPlanRequest>> blankTitleViolations =
                    validator.validate(
                            new DuplicateWorkoutPlanRequest(null, "   ", null, null, null, null));
            assertThat(blankTitleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("title");

            Set<ConstraintViolation<DuplicateWorkoutPlanRequest>> emptyTitleViolations =
                    validator.validate(
                            new DuplicateWorkoutPlanRequest(null, "", null, null, null, null));
            assertThat(emptyTitleViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("title");

            Set<ConstraintViolation<DuplicateWorkoutPlanRequest>> maxLengthViolations =
                    validator.validate(
                            new DuplicateWorkoutPlanRequest(
                                    null,
                                    "a".repeat(WorkoutPlan.MAX_TITLE_LENGTH + 1),
                                    "b".repeat(WorkoutPlan.MAX_GOAL_LENGTH + 1),
                                    "c".repeat(WorkoutPlan.MAX_NOTES_LENGTH + 1),
                                    null,
                                    null));
            assertThat(maxLengthViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("title", "goal", "notes");

            Set<ConstraintViolation<DuplicateWorkoutPlanRequest>> boundaryValid =
                    validator.validate(
                            new DuplicateWorkoutPlanRequest(
                                    UUID.randomUUID(),
                                    "a".repeat(WorkoutPlan.MAX_TITLE_LENGTH),
                                    "b".repeat(WorkoutPlan.MAX_GOAL_LENGTH),
                                    "c".repeat(WorkoutPlan.MAX_NOTES_LENGTH),
                                    LocalDate.of(2027, 1, 1),
                                    LocalDate.of(2027, 1, 1)));
            assertThat(boundaryValid).isEmpty();
        }
    }
}

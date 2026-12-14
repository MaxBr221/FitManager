package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ReorderWorkoutDaysRequestTest {

    @Test
    void validatesNonEmptyAndNonNullDayIdsAndConvertsToCommand() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        ReorderWorkoutDaysRequest valid =
                new ReorderWorkoutDaysRequest(List.of(firstId, secondId));
        assertThat(valid.toCommand())
                .isEqualTo(new ReorderWorkoutDaysCommand(List.of(firstId, secondId)));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(valid)).isEmpty();

            Set<ConstraintViolation<ReorderWorkoutDaysRequest>> nullListViolations =
                    validator.validate(new ReorderWorkoutDaysRequest(null));
            assertThat(nullListViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("dayIds");

            Set<ConstraintViolation<ReorderWorkoutDaysRequest>> emptyListViolations =
                    validator.validate(new ReorderWorkoutDaysRequest(List.of()));
            assertThat(emptyListViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("dayIds");

            Set<ConstraintViolation<ReorderWorkoutDaysRequest>> nullElementViolations =
                    validator.validate(
                            new ReorderWorkoutDaysRequest(Arrays.asList(firstId, null)));
            assertThat(nullElementViolations).isNotEmpty();
        }
    }
}

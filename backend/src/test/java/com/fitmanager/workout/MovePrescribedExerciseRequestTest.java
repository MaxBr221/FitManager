package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class MovePrescribedExerciseRequestTest {

    @Test
    void validatesTargetWorkoutDayAndOptionalPositionAndConvertsToCommand() {
        UUID targetDayId = UUID.randomUUID();

        MovePrescribedExerciseRequest appendRequest =
                new MovePrescribedExerciseRequest(targetDayId, null);
        assertThat(appendRequest.toCommand())
                .isEqualTo(new MovePrescribedExerciseCommand(targetDayId, null));

        MovePrescribedExerciseRequest positionedRequest =
                new MovePrescribedExerciseRequest(targetDayId, 2);
        assertThat(positionedRequest.toCommand())
                .isEqualTo(new MovePrescribedExerciseCommand(targetDayId, 2));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(appendRequest)).isEmpty();
            assertThat(validator.validate(positionedRequest)).isEmpty();

            Set<ConstraintViolation<MovePrescribedExerciseRequest>> missingTargetViolations =
                    validator.validate(new MovePrescribedExerciseRequest(null, 1));
            assertThat(missingTargetViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("targetWorkoutDayId");

            Set<ConstraintViolation<MovePrescribedExerciseRequest>> invalidPosViolations =
                    validator.validate(new MovePrescribedExerciseRequest(targetDayId, 0));
            assertThat(invalidPosViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("position");
        }
    }
}

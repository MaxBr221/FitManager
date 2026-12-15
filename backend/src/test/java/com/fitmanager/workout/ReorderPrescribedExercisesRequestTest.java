package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ReorderPrescribedExercisesRequestTest {

    @Test
    void validatesNonEmptyAndNonNullPrescribedExerciseIdsCopiesDefensivelyAndConvertsToCommand() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        List<UUID> mutableSource = new ArrayList<>(List.of(firstId, secondId));

        ReorderPrescribedExercisesRequest valid =
                new ReorderPrescribedExercisesRequest(mutableSource);
        mutableSource.add(UUID.randomUUID());
        assertThat(valid.prescribedExerciseIds()).containsExactly(firstId, secondId);
        assertThatThrownBy(() -> valid.prescribedExerciseIds().add(UUID.randomUUID()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(valid.toCommand())
                .isEqualTo(new ReorderPrescribedExercisesCommand(List.of(firstId, secondId)));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(valid)).isEmpty();

            Set<ConstraintViolation<ReorderPrescribedExercisesRequest>> nullListViolations =
                    validator.validate(new ReorderPrescribedExercisesRequest(null));
            assertThat(nullListViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("prescribedExerciseIds");

            Set<ConstraintViolation<ReorderPrescribedExercisesRequest>> emptyListViolations =
                    validator.validate(new ReorderPrescribedExercisesRequest(List.of()));
            assertThat(emptyListViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("prescribedExerciseIds");

            Set<ConstraintViolation<ReorderPrescribedExercisesRequest>> nullElementViolations =
                    validator.validate(
                            new ReorderPrescribedExercisesRequest(
                                    Arrays.asList(firstId, null)));
            assertThat(nullElementViolations).isNotEmpty();
        }
    }
}

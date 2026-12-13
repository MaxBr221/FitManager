package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class SaveCustomExerciseRequestTest {

    @Test
    void normalizesOptionalSpacesPreservingControlCharactersAndNullBytes() {
        SaveCustomExerciseRequest request =
                new SaveCustomExerciseRequest(
                        "  Supino Personalizado  ",
                        MuscleGroup.CHEST,
                        Equipment.DUMBBELL,
                        "  Execução controlada.  ",
                        "  https://youtu.be/rT7DgCr-3pg  ");

        assertThat(request.name()).isEqualTo("Supino Personalizado");
        assertThat(request.description()).isEqualTo("Execução controlada.");
        assertThat(request.videoUrl()).isEqualTo("https://youtu.be/rT7DgCr-3pg");
        assertThat(request.toCommand())
                .isEqualTo(
                        new SaveCustomExerciseCommand(
                                "Supino Personalizado",
                                MuscleGroup.CHEST,
                                Equipment.DUMBBELL,
                                "Execução controlada.",
                                "https://youtu.be/rT7DgCr-3pg"));

        SaveCustomExerciseRequest withControlAndBlankDescription =
                new SaveCustomExerciseRequest(
                        " Supino\nReto ",
                        null,
                        null,
                        "   \t   ",
                        " https://youtu.be/rT7DgCr-3pg\n ");

        assertThat(withControlAndBlankDescription.name()).isEqualTo("Supino\nReto");
        assertThat(withControlAndBlankDescription.description()).isNull();
        assertThat(withControlAndBlankDescription.videoUrl())
                .isEqualTo("https://youtu.be/rT7DgCr-3pg\n");

        SaveCustomExerciseRequest withNullBytes =
                new SaveCustomExerciseRequest(
                        " Supino\u0000 ",
                        null,
                        null,
                        " Descrição\u0000 ",
                        " https://youtu.be/rT7DgCr-3pg\u0000 ");

        assertThat(withNullBytes.name()).isEqualTo("Supino\u0000");
        assertThat(withNullBytes.description()).isEqualTo("Descrição\u0000");
        assertThat(withNullBytes.videoUrl()).isEqualTo("https://youtu.be/rT7DgCr-3pg\u0000");
    }

    @Test
    void validatesNotBlankAndMaxLengthConstraints() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            Set<ConstraintViolation<SaveCustomExerciseRequest>> blankNameViolations =
                    validator.validate(
                            new SaveCustomExerciseRequest("   ", null, null, null, null));
            assertThat(blankNameViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("name");

            Set<ConstraintViolation<SaveCustomExerciseRequest>> maxLenViolations =
                    validator.validate(
                            new SaveCustomExerciseRequest(
                                    "a".repeat(121),
                                    null,
                                    null,
                                    "b".repeat(1001),
                                    "c".repeat(501)));
            assertThat(maxLenViolations)
                    .extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("name", "description", "videoUrl");
        }
    }
}

package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ExecutionLoggingRequestTest {

    @Test
    void preservesControlCharsAndDistinguishesOmittedVsBlankNotes() {
        UUID exerciseId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        AddExecutedExerciseRequest addBlank = new AddExecutedExerciseRequest(exerciseId, "   ");
        assertThat(addBlank.toCommand().notes()).isNull();

        AddExecutedExerciseRequest addControl =
                new AddExecutedExerciseRequest(exerciseId, "\u000B");
        assertThat(addControl.toCommand().notes()).isEqualTo("\u000B");

        UpdateExecutedExerciseRequest updateOmitted =
                new UpdateExecutedExerciseRequest(ExecutedExerciseStatus.COMPLETED, null);
        assertThat(updateOmitted.toCommand().status()).isEqualTo(ExecutedExerciseStatus.COMPLETED);
        assertThat(updateOmitted.toCommand().notes()).isNull();

        UpdateExecutedExerciseRequest updateClear =
                new UpdateExecutedExerciseRequest(null, "   ");
        assertThat(updateClear.toCommand().notes()).isEmpty();

        UpdateExecutedExerciseRequest updateControl =
                new UpdateExecutedExerciseRequest(null, "\u000B");
        assertThat(updateControl.toCommand().notes()).isEqualTo("\u000B");

        SaveExecutedSetRequest saveSet =
                new SaveExecutedSetRequest(10, new BigDecimal("60.00"), true, "\u000B");
        assertThat(saveSet.toCommand().notes()).isEqualTo("\u000B");

        SaveExecutedSetRequest saveSetBlank =
                new SaveExecutedSetRequest(10, new BigDecimal("60.00"), true, "   ");
        assertThat(saveSetBlank.toCommand().notes()).isNull();
    }
}

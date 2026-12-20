package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutSessionRequestTest {

    @Test
    void normalizesStartAndCloseRequestsPreservingBlankVsOmittedAndControlChars() {
        UUID dayId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        StartWorkoutSessionRequest startBlank = new StartWorkoutSessionRequest(dayId, "   ");
        assertThat(startBlank.toCommand().workoutDayId()).isEqualTo(dayId);
        assertThat(startBlank.toCommand().notes()).isNull();

        StartWorkoutSessionRequest startControl = new StartWorkoutSessionRequest(null, "\u000B");
        assertThat(startControl.toCommand().notes()).isEqualTo("\u000B");

        StartWorkoutSessionRequest startText =
                new StartWorkoutSessionRequest(null, "  Treino leve.\nSem dor.  ");
        assertThat(startText.toCommand().workoutDayId()).isNull();
        assertThat(startText.toCommand().notes()).isEqualTo("Treino leve.\nSem dor.");

        CloseWorkoutSessionRequest closeOmitted = new CloseWorkoutSessionRequest(null);
        assertThat(closeOmitted.toCommand().notes()).isNull();

        CloseWorkoutSessionRequest closeClear = new CloseWorkoutSessionRequest("   ");
        assertThat(closeClear.toCommand().notes()).isEmpty();

        CloseWorkoutSessionRequest closeControl = new CloseWorkoutSessionRequest("\u000B");
        assertThat(closeControl.toCommand().notes()).isEqualTo("\u000B");

        CloseWorkoutSessionRequest closeUpdated = new CloseWorkoutSessionRequest("  Feito!  ");
        assertThat(closeUpdated.toCommand().notes()).isEqualTo("Feito!");
    }
}

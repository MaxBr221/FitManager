package com.fitmanager.execution;

import java.time.Instant;
import java.util.UUID;

/** Projeção leve de exercícios executados em sessões concluídas para cálculo de progressão (EVO-06). */
public record WorkoutSessionExerciseProjection(
        UUID sessionId, Instant sessionStartedAt, UUID executedExerciseId) {}

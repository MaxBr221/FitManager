package com.fitmanager.execution;

import java.util.UUID;

/** Comando para iniciar uma Sessão de Treino (vinculada a uma divisão prescrita ou avulsa). */
public record StartWorkoutSessionCommand(UUID workoutDayId, String notes) {}

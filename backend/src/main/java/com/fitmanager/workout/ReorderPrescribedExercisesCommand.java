package com.fitmanager.workout;

import java.util.List;
import java.util.UUID;

/**
 * Comando de aplicação para reordenação completa dos Exercícios Prescritos de uma Divisão de Treino.
 */
public record ReorderPrescribedExercisesCommand(List<UUID> prescribedExerciseIds) {}

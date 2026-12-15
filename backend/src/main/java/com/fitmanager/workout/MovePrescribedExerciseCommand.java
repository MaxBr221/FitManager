package com.fitmanager.workout;

import java.util.UUID;

/**
 * Comando de aplicação para mover um Exercício Prescrito entre Divisões de Treino da mesma Ficha.
 */
public record MovePrescribedExerciseCommand(UUID targetWorkoutDayId, Integer position) {}

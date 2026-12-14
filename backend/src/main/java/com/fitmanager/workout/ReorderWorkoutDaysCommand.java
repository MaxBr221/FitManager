package com.fitmanager.workout;

import java.util.List;
import java.util.UUID;

/** Comando de aplicação para reordenação completa das Divisões de Treino de uma Ficha. */
public record ReorderWorkoutDaysCommand(List<UUID> dayIds) {}

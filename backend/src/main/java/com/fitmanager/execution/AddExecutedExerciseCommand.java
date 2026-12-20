package com.fitmanager.execution;

import java.util.UUID;

/** Comando para adicionar um Exercício Executado avulso em uma Sessão de Treino em andamento. */
public record AddExecutedExerciseCommand(UUID exerciseId, String notes) {}

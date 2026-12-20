package com.fitmanager.execution;

/** Comando para concluir ou cancelar uma Sessão de Treino com observações finais opcionais. */
public record CloseWorkoutSessionCommand(String notes) {}

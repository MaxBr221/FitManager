package com.fitmanager.execution;

/** Comando para atualizar estado e/ou observações de um Exercício Executado na sessão. */
public record UpdateExecutedExerciseCommand(ExecutedExerciseStatus status, String notes) {}

package com.fitmanager.workout;

import java.time.LocalDate;

/**
 * Comando de aplicação para criação de Ficha de Treino em rascunho ({@code DRAFT}) vinculada a um
 * aluno no escopo da academia.
 */
public record CreateWorkoutPlanCommand(
        String title, String goal, String notes, LocalDate startsOn, LocalDate endsOn) {}

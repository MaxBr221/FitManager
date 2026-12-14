package com.fitmanager.workout;

import java.time.LocalDate;

/**
 * Comando de aplicação compartilhado para criação ({@code DRAFT}) e edição de metadados (título,
 * objetivo, vigência e observações) de uma Ficha de Treino no escopo da academia.
 */
public record SaveWorkoutPlanCommand(
        String title, String goal, String notes, LocalDate startsOn, LocalDate endsOn) {}

package com.fitmanager.workout;

/** Comando de aplicação compartilhado para criação e edição de Divisão de Treino. */
public record SaveWorkoutDayCommand(String divisionCode, String title, String notes) {}

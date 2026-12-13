package com.fitmanager.exercise;

/** Comando de aplicação para criação e atualização de Exercício Padrão. */
public record SaveStandardExerciseCommand(
        String name,
        MuscleGroup muscleGroup,
        Equipment equipment,
        String description,
        String videoUrl) {}

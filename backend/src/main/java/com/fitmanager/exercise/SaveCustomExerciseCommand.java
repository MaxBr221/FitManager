package com.fitmanager.exercise;

/** Comando de aplicação para criação e atualização de Exercício Personalizado de academia. */
public record SaveCustomExerciseCommand(
        String name,
        MuscleGroup muscleGroup,
        Equipment equipment,
        String description,
        String videoUrl) {}

package com.fitmanager.academy;

import java.math.BigDecimal;

/** Comando para criação ou atualização de um plano SaaS global (SAAS-05). */
public record SavePlanCommand(
        String code,
        String name,
        String description,
        BigDecimal monthlyPriceBrl,
        Integer maxActiveStudents,
        Integer maxActiveProfessionals,
        Integer maxCustomExercises) {}

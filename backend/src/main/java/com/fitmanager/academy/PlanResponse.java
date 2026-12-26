package com.fitmanager.academy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Saída segura de um plano SaaS global com preço em BRL ({@link BigDecimal}) e limites. */
public record PlanResponse(
        UUID id,
        String code,
        String name,
        String description,
        BigDecimal monthlyPriceBrl,
        Integer maxActiveStudents,
        Integer maxActiveProfessionals,
        Integer maxCustomExercises,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static PlanResponse from(Plan plan) {
        return new PlanResponse(
                plan.getId(),
                plan.getCode(),
                plan.getName(),
                plan.getDescription(),
                plan.getMonthlyPriceBrl(),
                plan.getMaxActiveStudents(),
                plan.getMaxActiveProfessionals(),
                plan.getMaxCustomExercises(),
                plan.isActive(),
                plan.getCreatedAt(),
                plan.getUpdatedAt());
    }
}

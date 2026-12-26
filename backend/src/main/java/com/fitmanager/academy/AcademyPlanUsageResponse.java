package com.fitmanager.academy;

import java.time.Instant;
import java.util.UUID;

/**
 * Uso agregado atual de recursos de uma academia frente aos limites do plano contratado (SAAS-05,
 * ADR-0001 — sem PII).
 */
public record AcademyPlanUsageResponse(
        UUID academyId,
        PlanResponse plan,
        long activeStudents,
        long activeProfessionals,
        long activeCustomExercises,
        Instant generatedAt) {}

package com.fitmanager.execution;

import com.fitmanager.common.exception.BadRequestException;

/** Critérios validados de filtro, limiares e paginação para alertas de revisão de ficha (EVO-08). */
public record WorkoutPlanReviewQuery(
        WorkoutPlanReviewReason reason,
        int expiringSoonDays,
        int planAgeDays,
        int completedSessionsThreshold,
        int inactivityDays,
        int page,
        int size) {

    public static final int DEFAULT_EXPIRING_SOON_DAYS = 7;
    public static final int MIN_EXPIRING_SOON_DAYS = 1;
    public static final int MAX_EXPIRING_SOON_DAYS = 90;

    public static final int DEFAULT_PLAN_AGE_DAYS = 42;
    public static final int MIN_PLAN_AGE_DAYS = 7;
    public static final int MAX_PLAN_AGE_DAYS = 365;

    public static final int DEFAULT_COMPLETED_SESSIONS_THRESHOLD = 20;
    public static final int MIN_COMPLETED_SESSIONS_THRESHOLD = 1;
    public static final int MAX_COMPLETED_SESSIONS_THRESHOLD = 200;

    public static final int DEFAULT_INACTIVITY_DAYS = 14;
    public static final int MIN_INACTIVITY_DAYS = 1;
    public static final int MAX_INACTIVITY_DAYS = 365;

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public WorkoutPlanReviewQuery {
        requireRange(
                expiringSoonDays,
                MIN_EXPIRING_SOON_DAYS,
                MAX_EXPIRING_SOON_DAYS,
                "Janela de vencimento próximo (expiringSoonDays)");
        requireRange(
                planAgeDays,
                MIN_PLAN_AGE_DAYS,
                MAX_PLAN_AGE_DAYS,
                "Idade mínima da ficha (planAgeDays)");
        requireRange(
                completedSessionsThreshold,
                MIN_COMPLETED_SESSIONS_THRESHOLD,
                MAX_COMPLETED_SESSIONS_THRESHOLD,
                "Limite de sessões concluídas (completedSessionsThreshold)");
        requireRange(
                inactivityDays,
                MIN_INACTIVITY_DAYS,
                MAX_INACTIVITY_DAYS,
                "Janela de inatividade (inactivityDays)");
        if (page < 0) {
            throw new BadRequestException("Página deve ser maior ou igual a 0.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new BadRequestException(
                    "Tamanho da página deve estar entre 1 e " + MAX_SIZE + ".");
        }
    }

    public static WorkoutPlanReviewQuery defaults() {
        return defaultPreview(null, DEFAULT_SIZE);
    }

    public static WorkoutPlanReviewQuery defaultPreview(WorkoutPlanReviewReason reason, int size) {
        return new WorkoutPlanReviewQuery(
                reason,
                DEFAULT_EXPIRING_SOON_DAYS,
                DEFAULT_PLAN_AGE_DAYS,
                DEFAULT_COMPLETED_SESSIONS_THRESHOLD,
                DEFAULT_INACTIVITY_DAYS,
                DEFAULT_PAGE,
                size);
    }

    private static void requireRange(int value, int min, int max, String label) {
        if (value < min || value > max) {
            throw new BadRequestException(label + " deve estar entre " + min + " e " + max + ".");
        }
    }
}

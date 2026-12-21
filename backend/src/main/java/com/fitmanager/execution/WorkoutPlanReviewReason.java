package com.fitmanager.execution;

/** Motivos informativos pelos quais uma ficha liberada pode precisar de revisão humana (EVO-08). */
public enum WorkoutPlanReviewReason {
    EXPIRED(1),
    EXPIRING_SOON(2),
    NO_RECENT_ACTIVITY(3),
    STALE_AGE(4),
    HIGH_USAGE(5);

    private final int priority;

    WorkoutPlanReviewReason(int priority) {
        this.priority = priority;
    }

    public int priority() {
        return priority;
    }
}

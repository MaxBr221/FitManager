package com.fitmanager.dashboard;

import com.fitmanager.workout.WorkoutPlanStatus;
import java.util.UUID;

/** Contagem agrupada de fichas por aluno e estado (DRAFT/ARCHIVED) (DSH-02). */
public record DashboardPlanStatusCountProjection(
        UUID studentId, WorkoutPlanStatus status, long total) {}

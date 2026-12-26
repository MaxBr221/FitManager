package com.fitmanager.assistant;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Resumo factual e determinístico do histórico de treinos e avaliações de um aluno (IA-02). */
public record StudentHistorySummaryResponse(
        UUID studentId,
        int windowDays,
        Instant windowStart,
        Instant windowEnd,
        long completedSessions,
        long cancelledSessions,
        long inProgressSessions,
        long completedSets,
        BigDecimal totalVolumeKg,
        long assessmentsCount,
        long pendingExerciseRequests,
        String latestAssessmentSummary,
        boolean includesPrivateAssessmentObservations,
        String latestPrivateAssessmentNote,
        String summaryText,
        String disclaimer,
        String provider,
        Instant generatedAt) {

    @Override
    public String toString() {
        return "StudentHistorySummaryResponse[studentId="
                + studentId
                + ", windowDays="
                + windowDays
                + ", completedSessions="
                + completedSessions
                + ", includesPrivateNotes="
                + includesPrivateAssessmentObservations
                + ", provider="
                + provider
                + "]";
    }
}

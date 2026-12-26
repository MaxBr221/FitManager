package com.fitmanager.assistant;

import com.fitmanager.common.tenancy.AcademyScope;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera pontos objetivos e determinísticos (custo \$0) para avaliação humana do profissional, sem
 * alterar fichas automaticamente (IA-04, ADR-0003).
 */
@Service
@Transactional(readOnly = true)
public class AssistantSuggestionsService {

    private static final int MAX_EXERCISE_SUGGESTIONS = 5;

    private final AssistantHistorySummaryService summaryService;
    private final AssistantTrendsService trendsService;
    private final Clock clock;

    public AssistantSuggestionsService(
            AssistantHistorySummaryService summaryService,
            AssistantTrendsService trendsService,
            Clock clock) {
        this.summaryService =
                Objects.requireNonNull(summaryService, "summaryService não pode ser nulo.");
        this.trendsService =
                Objects.requireNonNull(trendsService, "trendsService não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public StudentReviewSuggestionsResponse suggestForProfessional(
            AcademyScope scope, UUID studentId, Integer requestedWindowDays) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);

        StudentHistorySummaryResponse summary =
                summaryService.summarizeForProfessional(scope, studentId, requestedWindowDays);
        StudentTrendsResponse trends =
                trendsService.analyzeForProfessional(scope, studentId, requestedWindowDays);

        List<StudentReviewSuggestionsResponse.ReviewSuggestionItem> items =
                deriveSuggestions(summary, trends);

        return new StudentReviewSuggestionsResponse(
                studentId,
                summary.windowDays(),
                items,
                AssistantAccessPolicy.ANALYTICAL_DISCLAIMER,
                Instant.now(clock));
    }

    static List<StudentReviewSuggestionsResponse.ReviewSuggestionItem> deriveSuggestions(
            StudentHistorySummaryResponse summary, StudentTrendsResponse trends) {
        List<StudentReviewSuggestionsResponse.ReviewSuggestionItem> items = new ArrayList<>();

        if (summary.completedSessions() == 0) {
            items.add(
                    item(
                            SuggestionCategory.LOW_FREQUENCY,
                            SuggestionSeverity.ATTENTION,
                            "Nenhuma sessão concluída no período",
                            "O aluno não concluiu sessões nos últimos "
                                    + summary.windowDays()
                                    + " dias. Avalie contato de acompanhamento e eventuais"
                                    + " barreiras de rotina.",
                            null));
        } else if (trends.adherenceTrend().direction() == TrendDirection.DECLINING) {
            items.add(
                    item(
                            SuggestionCategory.LOW_FREQUENCY,
                            SuggestionSeverity.ATTENTION,
                            "Queda de frequência recente",
                            "As sessões concluídas caíram na segunda metade do período ("
                                    + trends.adherenceTrend().previousValue().toPlainString()
                                    + " para "
                                    + trends.adherenceTrend().currentValue().toPlainString()
                                    + "). Considere revisar volume ou horários.",
                            null));
        }

        if (trends.volumeTrend().direction() == TrendDirection.DECLINING) {
            items.add(
                    item(
                            SuggestionCategory.VOLUME_DROP,
                            SuggestionSeverity.ATTENTION,
                            "Redução de volume total",
                            "O volume acumulado reduziu de "
                                    + trends.volumeTrend().previousValue().toPlainString()
                                    + " kg para "
                                    + trends.volumeTrend().currentValue().toPlainString()
                                    + " kg. Verifique se faz parte do ciclo planejado.",
                            null));
        }

        int addedExerciseItems = 0;
        for (StudentTrendsResponse.ExerciseLoadTrend ex : trends.exerciseTrends()) {
            if (addedExerciseItems >= MAX_EXERCISE_SUGGESTIONS) {
                break;
            }
            if (ex.direction() == TrendDirection.IMPROVING) {
                items.add(
                        item(
                                SuggestionCategory.LOAD_PROGRESSION_OPPORTUNITY,
                                SuggestionSeverity.INFO,
                                "Progressão detectada em " + ex.exerciseName(),
                                "Carga máxima subiu de "
                                        + ex.previousMaxLoadKg().toPlainString()
                                        + " kg para "
                                        + ex.currentMaxLoadKg().toPlainString()
                                        + " kg. Avalie atualizar a meta prescrita.",
                                ex.exerciseId()));
                addedExerciseItems++;
            } else if (ex.direction() == TrendDirection.STABLE) {
                items.add(
                        item(
                                SuggestionCategory.LOAD_PLATEAU,
                                SuggestionSeverity.INFO,
                                "Estabilidade de carga em " + ex.exerciseName(),
                                "Carga máxima manteve-se próxima de "
                                        + ex.currentMaxLoadKg().toPlainString()
                                        + " kg. Avalie se cabe novo estímulo ou manutenção.",
                                ex.exerciseId()));
                addedExerciseItems++;
            }
        }

        if (summary.pendingExerciseRequests() > 0) {
            items.add(
                    item(
                            SuggestionCategory.PENDING_EXERCISE_REQUESTS,
                            SuggestionSeverity.ATTENTION,
                            "Solicitações de exercício pendentes",
                            "Existem "
                                    + summary.pendingExerciseRequests()
                                    + " solicitação(ões) enviada(s) pelo aluno aguardando revisão"
                                    + " humana.",
                            null));
        }

        if (summary.windowDays() >= 30 && summary.assessmentsCount() == 0) {
            items.add(
                    item(
                            SuggestionCategory.NO_RECENT_ASSESSMENT,
                            SuggestionSeverity.INFO,
                            "Sem avaliação física recente",
                            "Nenhuma avaliação física foi registrada nos últimos "
                                    + summary.windowDays()
                                    + " dias. Avalie agendar nova coleta de acompanhamento.",
                            null));
        }

        return items;
    }

    private static StudentReviewSuggestionsResponse.ReviewSuggestionItem item(
            SuggestionCategory category,
            SuggestionSeverity severity,
            String title,
            String rationale,
            UUID referenceExerciseId) {
        AssistantSafetyGuard.assertSafeGeneratedText(title);
        AssistantSafetyGuard.assertSafeGeneratedText(rationale);
        return new StudentReviewSuggestionsResponse.ReviewSuggestionItem(
                category,
                severity,
                title,
                rationale,
                referenceExerciseId,
                AssistantSafetyGuard.requiresExplicitHumanApproval(
                        AssistantUseCase.REVIEW_SUGGESTIONS),
                AssistantSuggestionStatus.PENDING_REVIEW);
    }
}

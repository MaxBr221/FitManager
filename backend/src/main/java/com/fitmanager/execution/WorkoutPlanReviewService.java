package com.fitmanager.execution;

import com.fitmanager.common.tenancy.AcademyScope;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço estritamente somente leitura para sinalizar fichas liberadas que podem precisar de
 * revisão humana, sem realizar qualquer alteração automática (EVO-08, §§7.3–7.4).
 */
@Service
@Transactional(readOnly = true)
public class WorkoutPlanReviewService {

    private final WorkoutPlanReviewQueryRepository reviewQueryRepository;
    private final Clock clock;

    public WorkoutPlanReviewService(
            WorkoutPlanReviewQueryRepository reviewQueryRepository, Clock clock) {
        this.reviewQueryRepository =
                Objects.requireNonNull(
                        reviewQueryRepository, "reviewQueryRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public WorkoutPlanReviewPageResponse listAlerts(
            AcademyScope scope, WorkoutPlanReviewQuery query) {
        ExecutionAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Instant evaluatedAt = Instant.now(clock);
        List<WorkoutPlanReviewProjection> candidates =
                reviewQueryRepository.findReleasedPlanCandidates(scope.academyId());
        return WorkoutPlanReviewEvaluator.evaluateAndPage(candidates, query, evaluatedAt);
    }
}

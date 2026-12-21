package com.fitmanager.dashboard;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.ExecutedExerciseRepository;
import com.fitmanager.execution.ExecutedSetRepository;
import com.fitmanager.execution.WorkoutSessionSummaryBatchLoader;
import com.fitmanager.execution.WorkoutSessionSummaryResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço somente leitura para o feed de atividade recente dos alunos no painel do profissional,
 * com carregamento em lote de resumos planejado vs realizado (DSH-04, ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class DashboardRecentActivityService {

    private final DashboardRecentActivityQueryRepository queryRepository;
    private final ExecutedExerciseRepository executedExerciseRepository;
    private final ExecutedSetRepository executedSetRepository;
    private final Clock clock;

    public DashboardRecentActivityService(
            DashboardRecentActivityQueryRepository queryRepository,
            ExecutedExerciseRepository executedExerciseRepository,
            ExecutedSetRepository executedSetRepository,
            Clock clock) {
        this.queryRepository =
                Objects.requireNonNull(queryRepository, "queryRepository não pode ser nulo.");
        this.executedExerciseRepository =
                Objects.requireNonNull(
                        executedExerciseRepository,
                        "executedExerciseRepository não pode ser nulo.");
        this.executedSetRepository =
                Objects.requireNonNull(
                        executedSetRepository, "executedSetRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public DashboardRecentActivityResponse list(
            AcademyScope scope, DashboardRecentActivityQuery query) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem consultar o painel.");
        }
        Objects.requireNonNull(query, "query não pode ser nulo.");
        UUID academyId = scope.academyId();
        Instant cutoffAt = query.cutoffAt(Instant.now(clock));

        List<DashboardRecentActivityRowProjection> rows =
                queryRepository.findRecentSessions(academyId, cutoffAt, query);
        if (rows.isEmpty()) {
            return new DashboardRecentActivityResponse(query.days(), cutoffAt, query.limit(), List.of());
        }

        List<UUID> sessionIds =
                rows.stream().map(DashboardRecentActivityRowProjection::sessionId).toList();
        Map<UUID, WorkoutSessionSummaryResponse> summariesBySessionId =
                WorkoutSessionSummaryBatchLoader.loadBySessionIds(
                        sessionIds,
                        academyId,
                        executedExerciseRepository,
                        executedSetRepository);

        List<DashboardRecentActivityItemResponse> items =
                rows.stream()
                        .map(
                                row ->
                                        new DashboardRecentActivityItemResponse(
                                                row.sessionId(),
                                                row.studentId(),
                                                row.studentName(),
                                                row.workoutPlanId(),
                                                row.workoutPlanTitle(),
                                                row.status(),
                                                row.startedAt(),
                                                row.completedAt(),
                                                row.cancelledAt(),
                                                summariesBySessionId.get(row.sessionId())))
                        .toList();

        return new DashboardRecentActivityResponse(query.days(), cutoffAt, query.limit(), items);
    }
}

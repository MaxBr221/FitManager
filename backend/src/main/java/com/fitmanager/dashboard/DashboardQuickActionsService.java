package com.fitmanager.dashboard;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço somente leitura que monta o catálogo determinístico de atalhos rápidos do painel do
 * profissional com contadores reais reutilizando {@code DSH-01}, {@code DSH-02} e {@code DSH-04}
 * (DSH-05, ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class DashboardQuickActionsService {

    private static final int RECENT_ACTIVITY_DAYS = DashboardRecentActivityQuery.DEFAULT_DAYS;
    private static final DashboardStudentsQuery ACTIVE_WITHOUT_RELEASED_PLAN_QUERY =
            new DashboardStudentsQuery(
                    null, true, DashboardPlanStateFilter.WITHOUT_RELEASED, 0, 1);

    private final DashboardSummaryService summaryService;
    private final DashboardStudentsService studentsService;
    private final DashboardRecentActivityQueryRepository recentActivityQueryRepository;
    private final Clock clock;

    public DashboardQuickActionsService(
            DashboardSummaryService summaryService,
            DashboardStudentsService studentsService,
            DashboardRecentActivityQueryRepository recentActivityQueryRepository,
            Clock clock) {
        this.summaryService =
                Objects.requireNonNull(summaryService, "summaryService não pode ser nulo.");
        this.studentsService =
                Objects.requireNonNull(studentsService, "studentsService não pode ser nulo.");
        this.recentActivityQueryRepository =
                Objects.requireNonNull(
                        recentActivityQueryRepository,
                        "recentActivityQueryRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public DashboardQuickActionsResponse list(AcademyScope scope) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem consultar o painel.");
        }
        Instant now = Instant.now(clock);
        Instant cutoffAt = DashboardRecentActivityQuery.defaults().cutoffAt(now);

        DashboardSummaryResponse summary = summaryService.getSummary(scope);
        long studentsWithoutReleasedPlanCount =
                studentsService
                        .list(scope, ACTIVE_WITHOUT_RELEASED_PLAN_QUERY)
                        .totalElements();
        long recentActivityCount =
                recentActivityQueryRepository.countRecentSessions(scope.academyId(), cutoffAt);

        List<DashboardQuickActionItemResponse> items =
                List.of(
                        new DashboardQuickActionItemResponse(
                                DashboardQuickActionId.CREATE_STUDENT,
                                "Cadastrar aluno",
                                "Pré-cadastra um novo aluno na academia e gera o convite de"
                                        + " ativação.",
                                "POST",
                                "/api/v1/students",
                                true,
                                null),
                        new DashboardQuickActionItemResponse(
                                DashboardQuickActionId.CREATE_CUSTOM_EXERCISE,
                                "Criar exercício personalizado",
                                "Adiciona um novo exercício exclusivo ao catálogo da academia.",
                                "POST",
                                "/api/v1/exercises",
                                true,
                                null),
                        new DashboardQuickActionItemResponse(
                                DashboardQuickActionId.VIEW_PENDING_ACTIVATIONS,
                                "Ver ativações pendentes",
                                "Lista alunos ativos que ainda não concluíram a ativação da conta.",
                                "GET",
                                "/api/v1/students?active=true&userStatus=PENDING_ACTIVATION",
                                true,
                                summary.pendingActivationCount()),
                        new DashboardQuickActionItemResponse(
                                DashboardQuickActionId.VIEW_STUDENTS_WITHOUT_PLAN,
                                "Ver alunos sem ficha",
                                "Lista alunos ativos sem ficha liberada.",
                                "GET",
                                "/api/v1/dashboard/students-overview?active=true"
                                        + "&planState=WITHOUT_RELEASED",
                                true,
                                studentsWithoutReleasedPlanCount),
                        new DashboardQuickActionItemResponse(
                                DashboardQuickActionId.REVIEW_PENDING_PLANS,
                                "Revisar fichas pendentes",
                                "Exibe fichas liberadas que possuem alerta informativo de revisão.",
                                "GET",
                                "/api/v1/dashboard/pending-reviews",
                                true,
                                summary.plansNeedingReviewCount()),
                        new DashboardQuickActionItemResponse(
                                DashboardQuickActionId.VIEW_RECENT_ACTIVITY,
                                "Ver atividade recente",
                                "Acompanha as sessões de treino registradas nos últimos "
                                        + RECENT_ACTIVITY_DAYS
                                        + " dias.",
                                "GET",
                                "/api/v1/dashboard/recent-activity?days=" + RECENT_ACTIVITY_DAYS,
                                true,
                                recentActivityCount));

        return new DashboardQuickActionsResponse(now, items);
    }
}

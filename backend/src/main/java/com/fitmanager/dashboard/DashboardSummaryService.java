package com.fitmanager.dashboard;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.WorkoutPlanReviewQuery;
import com.fitmanager.execution.WorkoutPlanReviewService;
import com.fitmanager.identity.MembershipAggregateRow;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agregação somente leitura dos contadores de alunos e fichas pendentes de revisão no painel do
 * profissional, reutilizando {@code identity} e {@code WorkoutPlanReviewService} (DSH-01, DSH-03,
 * ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class DashboardSummaryService {

    private final UserAcademyMembershipRepository membershipRepository;
    private final WorkoutPlanReviewService workoutPlanReviewService;
    private final Clock clock;

    public DashboardSummaryService(
            UserAcademyMembershipRepository membershipRepository,
            WorkoutPlanReviewService workoutPlanReviewService,
            Clock clock) {
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.workoutPlanReviewService =
                Objects.requireNonNull(
                        workoutPlanReviewService, "workoutPlanReviewService não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public DashboardSummaryResponse getSummary(AcademyScope scope) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem consultar o painel.");
        }
        List<MembershipAggregateRow> rows =
                membershipRepository.aggregateByAcademyId(scope.academyId());

        long activeStudentsCount = 0;
        long totalActiveMemberships = 0;
        long pendingActivationCount = 0;
        long inactiveStudentsCount = 0;

        for (MembershipAggregateRow row : rows) {
            if (row.role() != MembershipRole.STUDENT) {
                continue;
            }
            if (row.active()) {
                totalActiveMemberships += row.total();
                if (row.userStatus() == UserStatus.ACTIVE) {
                    activeStudentsCount += row.total();
                } else if (row.userStatus() == UserStatus.PENDING_ACTIVATION) {
                    pendingActivationCount += row.total();
                }
            } else {
                inactiveStudentsCount += row.total();
            }
        }

        long plansNeedingReviewCount =
                workoutPlanReviewService
                        .listAlerts(scope, WorkoutPlanReviewQuery.defaultPreview(null, 1))
                        .totalElements();

        return new DashboardSummaryResponse(
                activeStudentsCount,
                totalActiveMemberships,
                pendingActivationCount,
                inactiveStudentsCount,
                plansNeedingReviewCount,
                Instant.now(clock));
    }
}

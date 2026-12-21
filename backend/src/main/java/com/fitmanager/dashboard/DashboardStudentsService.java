package com.fitmanager.dashboard;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.workout.WorkoutPlanStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listagem organizada e somente leitura de alunos e suas fichas no painel do profissional,
 * carregando contagens DRAFT/ARCHIVED em lote sem N+1 (DSH-02, ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class DashboardStudentsService {

    private final DashboardStudentsQueryRepository queryRepository;
    private final Clock clock;

    public DashboardStudentsService(
            DashboardStudentsQueryRepository queryRepository, Clock clock) {
        this.queryRepository =
                Objects.requireNonNull(queryRepository, "queryRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public DashboardStudentsPageResponse list(AcademyScope scope, DashboardStudentsQuery query) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem consultar o painel.");
        }
        Objects.requireNonNull(query, "query não pode ser nulo.");
        UUID academyId = scope.academyId();
        Page<DashboardStudentRowProjection> pageResult =
                queryRepository.searchStudents(academyId, query);
        List<DashboardStudentRowProjection> rows = pageResult.getContent();
        if (rows.isEmpty()) {
            return DashboardStudentsPageResponse.from(pageResult, List.of());
        }

        List<UUID> studentIds =
                rows.stream().map(DashboardStudentRowProjection::studentId).toList();
        Map<UUID, Map<WorkoutPlanStatus, Long>> countsByStudent = new HashMap<>();
        for (DashboardPlanStatusCountProjection countRow :
                queryRepository.countPlansByStudentIdsAndStatuses(academyId, studentIds)) {
            countsByStudent
                    .computeIfAbsent(
                            countRow.studentId(), id -> new EnumMap<>(WorkoutPlanStatus.class))
                    .put(countRow.status(), countRow.total());
        }

        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        List<DashboardStudentOverviewItemResponse> items =
                rows.stream()
                        .map(
                                row -> {
                                    Map<WorkoutPlanStatus, Long> counts =
                                            countsByStudent.getOrDefault(row.studentId(), Map.of());
                                    CurrentPlanSummaryResponse currentPlan =
                                            row.releasedPlanId() == null
                                                    ? null
                                                    : new CurrentPlanSummaryResponse(
                                                            row.releasedPlanId(),
                                                            row.releasedPlanTitle(),
                                                            row.releasedPlanStartsOn(),
                                                            row.releasedPlanEndsOn(),
                                                            row.releasedPlanReleasedAt(),
                                                            isWithinValidityWindow(
                                                                    row.releasedPlanStartsOn(),
                                                                    row.releasedPlanEndsOn(),
                                                                    todayUtc));
                                    return new DashboardStudentOverviewItemResponse(
                                            row.studentId(),
                                            row.name(),
                                            row.email(),
                                            row.active(),
                                            row.userStatus(),
                                            currentPlan,
                                            counts.getOrDefault(WorkoutPlanStatus.DRAFT, 0L),
                                            counts.getOrDefault(WorkoutPlanStatus.ARCHIVED, 0L));
                                })
                        .toList();

        return DashboardStudentsPageResponse.from(pageResult, items);
    }

    private static boolean isWithinValidityWindow(
            LocalDate startsOn, LocalDate endsOn, LocalDate todayUtc) {
        boolean afterOrOnStart = startsOn == null || !todayUtc.isBefore(startsOn);
        boolean beforeOrOnEnd = endsOn == null || !todayUtc.isAfter(endsOn);
        return afterOrOnStart && beforeOrOnEnd;
    }
}

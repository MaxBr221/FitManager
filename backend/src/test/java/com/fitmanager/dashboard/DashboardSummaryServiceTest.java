package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.WorkoutPlanReviewPageResponse;
import com.fitmanager.execution.WorkoutPlanReviewQuery;
import com.fitmanager.execution.WorkoutPlanReviewService;
import com.fitmanager.identity.MembershipAggregateRow;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class DashboardSummaryServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T23:30:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private UserAcademyMembershipRepository membershipRepository;
    private WorkoutPlanReviewService workoutPlanReviewService;
    private DashboardSummaryService service;
    private AcademyScope proScope;
    private AcademyScope studentScope;

    @BeforeEach
    void setUp() {
        membershipRepository = mock(UserAcademyMembershipRepository.class);
        workoutPlanReviewService = mock(WorkoutPlanReviewService.class);
        service =
                new DashboardSummaryService(
                        membershipRepository, workoutPlanReviewService, FIXED_CLOCK);
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    }

    @Test
    void aggregatesStudentCountsExcludingProfessionalsAndReturnsGeneratedAt() {
        when(membershipRepository.aggregateByAcademyId(ACADEMY_ID))
                .thenReturn(
                        List.of(
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT, true, UserStatus.ACTIVE, 5),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT,
                                        true,
                                        UserStatus.PENDING_ACTIVATION,
                                        2),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT, true, UserStatus.INACTIVE, 1),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT, false, UserStatus.ACTIVE, 3),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT,
                                        false,
                                        UserStatus.PENDING_ACTIVATION,
                                        1),
                                new MembershipAggregateRow(
                                        MembershipRole.PROFESSIONAL, true, UserStatus.ACTIVE, 4)));
        WorkoutPlanReviewQuery countQuery = WorkoutPlanReviewQuery.defaultPreview(null, 1);
        when(workoutPlanReviewService.listAlerts(proScope, countQuery))
                .thenReturn(new WorkoutPlanReviewPageResponse(FIXED_NOW, List.of(), 0, 1, 3, 3));

        DashboardSummaryResponse summary = service.getSummary(proScope);

        assertThat(summary.activeStudentsCount()).isEqualTo(5);
        assertThat(summary.totalActiveMemberships()).isEqualTo(8);
        assertThat(summary.pendingActivationCount()).isEqualTo(2);
        assertThat(summary.inactiveStudentsCount()).isEqualTo(4);
        assertThat(summary.plansNeedingReviewCount()).isEqualTo(3);
        assertThat(summary.generatedAt()).isEqualTo(FIXED_NOW);
        verify(membershipRepository).aggregateByAcademyId(ACADEMY_ID);
        verify(workoutPlanReviewService).listAlerts(proScope, countQuery);
    }

    @Test
    void returnsZerosForEmptyAcademy() {
        WorkoutPlanReviewQuery countQuery = WorkoutPlanReviewQuery.defaultPreview(null, 1);
        when(membershipRepository.aggregateByAcademyId(ACADEMY_ID)).thenReturn(List.of());
        when(workoutPlanReviewService.listAlerts(proScope, countQuery))
                .thenReturn(new WorkoutPlanReviewPageResponse(FIXED_NOW, List.of(), 0, 1, 0, 0));

        DashboardSummaryResponse empty = service.getSummary(proScope);
        assertThat(empty)
                .isEqualTo(new DashboardSummaryResponse(0, 0, 0, 0, 0, FIXED_NOW));
        verify(membershipRepository).aggregateByAcademyId(ACADEMY_ID);
        verify(workoutPlanReviewService).listAlerts(proScope, countQuery);
    }

    @Test
    void rejectsNullOrStudentScopeWithoutCallingRepository() {
        assertThatThrownBy(() -> service.getSummary(studentScope))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getSummary(null))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(membershipRepository, workoutPlanReviewService);
    }
}

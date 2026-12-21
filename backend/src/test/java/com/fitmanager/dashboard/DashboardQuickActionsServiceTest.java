package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class DashboardQuickActionsServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-21T20:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private DashboardSummaryService summaryService;
    private DashboardStudentsService studentsService;
    private DashboardRecentActivityQueryRepository recentActivityQueryRepository;
    private DashboardQuickActionsService service;
    private AcademyScope proScope;
    private AcademyScope studentScope;

    @BeforeEach
    void setUp() {
        summaryService = mock(DashboardSummaryService.class);
        studentsService = mock(DashboardStudentsService.class);
        recentActivityQueryRepository = mock(DashboardRecentActivityQueryRepository.class);
        service =
                new DashboardQuickActionsService(
                        summaryService,
                        studentsService,
                        recentActivityQueryRepository,
                        FIXED_CLOCK);
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    }

    @Test
    void returnsDeterministicSixQuickActionsWithLiveBadges() {
        DashboardSummaryResponse summary =
                new DashboardSummaryResponse(5, 7, 2, 1, 3, FIXED_NOW);
        DashboardStudentsQuery withoutPlanQuery =
                new DashboardStudentsQuery(
                        null, true, DashboardPlanStateFilter.WITHOUT_RELEASED, 0, 1);
        DashboardStudentsPageResponse withoutPlanPage =
                new DashboardStudentsPageResponse(List.of(), 0, 1, 4, 4);
        Instant cutoff = FIXED_NOW.minus(Duration.ofDays(7));

        when(summaryService.getSummary(proScope)).thenReturn(summary);
        when(studentsService.list(proScope, withoutPlanQuery)).thenReturn(withoutPlanPage);
        when(recentActivityQueryRepository.countRecentSessions(ACADEMY_ID, cutoff)).thenReturn(9L);

        DashboardQuickActionsResponse response = service.list(proScope);

        assertThat(response.generatedAt()).isEqualTo(FIXED_NOW);
        assertThat(response.items()).hasSize(6);
        assertThat(response.items())
                .extracting(DashboardQuickActionItemResponse::id)
                .containsExactly(
                        DashboardQuickActionId.CREATE_STUDENT,
                        DashboardQuickActionId.CREATE_CUSTOM_EXERCISE,
                        DashboardQuickActionId.VIEW_PENDING_ACTIVATIONS,
                        DashboardQuickActionId.VIEW_STUDENTS_WITHOUT_PLAN,
                        DashboardQuickActionId.REVIEW_PENDING_PLANS,
                        DashboardQuickActionId.VIEW_RECENT_ACTIVITY);

        DashboardQuickActionItemResponse createStudent = response.items().get(0);
        assertThat(createStudent.apiMethod()).isEqualTo("POST");
        assertThat(createStudent.apiPath()).isEqualTo("/api/v1/students");
        assertThat(createStudent.enabled()).isTrue();
        assertThat(createStudent.badgeCount()).isNull();

        DashboardQuickActionItemResponse createExercise = response.items().get(1);
        assertThat(createExercise.apiMethod()).isEqualTo("POST");
        assertThat(createExercise.apiPath()).isEqualTo("/api/v1/exercises");
        assertThat(createExercise.enabled()).isTrue();
        assertThat(createExercise.badgeCount()).isNull();

        DashboardQuickActionItemResponse pendingActivations = response.items().get(2);
        assertThat(pendingActivations.apiMethod()).isEqualTo("GET");
        assertThat(pendingActivations.apiPath())
                .isEqualTo("/api/v1/students?active=true&userStatus=PENDING_ACTIVATION");
        assertThat(pendingActivations.badgeCount()).isEqualTo(2L);

        DashboardQuickActionItemResponse withoutPlan = response.items().get(3);
        assertThat(withoutPlan.apiMethod()).isEqualTo("GET");
        assertThat(withoutPlan.apiPath())
                .isEqualTo(
                        "/api/v1/dashboard/students-overview?active=true&planState=WITHOUT_RELEASED");
        assertThat(withoutPlan.badgeCount()).isEqualTo(4L);

        DashboardQuickActionItemResponse pendingReviews = response.items().get(4);
        assertThat(pendingReviews.apiMethod()).isEqualTo("GET");
        assertThat(pendingReviews.apiPath()).isEqualTo("/api/v1/dashboard/pending-reviews");
        assertThat(pendingReviews.badgeCount()).isEqualTo(3L);

        DashboardQuickActionItemResponse recentActivity = response.items().get(5);
        assertThat(recentActivity.apiMethod()).isEqualTo("GET");
        assertThat(recentActivity.apiPath()).isEqualTo("/api/v1/dashboard/recent-activity?days=7");
        assertThat(recentActivity.badgeCount()).isEqualTo(9L);
        assertThat(response.items())
                .allSatisfy(
                        item -> {
                            assertThat(item.label()).isNotBlank();
                            assertThat(item.description()).isNotBlank();
                            assertThat(item.enabled()).isTrue();
                        });
    }

    @Test
    void rejectsNonProfessionalScopesWithoutTouchingDependencies() {
        assertThatThrownBy(() -> service.list(studentScope))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(null)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(summaryService, studentsService, recentActivityQueryRepository);
    }

    @Test
    void enforcesDtoInvariantsAndZeroBadgesForEmptyAcademy() {
        DashboardSummaryResponse emptySummary =
                new DashboardSummaryResponse(0, 0, 0, 0, 0, FIXED_NOW);
        DashboardStudentsQuery withoutPlanQuery =
                new DashboardStudentsQuery(
                        null, true, DashboardPlanStateFilter.WITHOUT_RELEASED, 0, 1);
        DashboardStudentsPageResponse emptyPage =
                new DashboardStudentsPageResponse(List.of(), 0, 1, 0, 0);
        Instant cutoff = DashboardRecentActivityQuery.defaults().cutoffAt(FIXED_NOW);

        when(summaryService.getSummary(proScope)).thenReturn(emptySummary);
        when(studentsService.list(proScope, withoutPlanQuery)).thenReturn(emptyPage);
        when(recentActivityQueryRepository.countRecentSessions(ACADEMY_ID, cutoff)).thenReturn(0L);

        DashboardQuickActionsResponse response = service.list(proScope);
        assertThat(response.items().get(0).badgeCount()).isNull();
        assertThat(response.items().get(1).badgeCount()).isNull();
        assertThat(response.items().subList(2, 6))
                .extracting(DashboardQuickActionItemResponse::badgeCount)
                .containsExactly(0L, 0L, 0L, 0L);

        assertThatThrownBy(
                        () ->
                                new DashboardQuickActionItemResponse(
                                        DashboardQuickActionId.CREATE_STUDENT,
                                        "Cadastrar",
                                        "Desc",
                                        "POST",
                                        "/api/v1/students",
                                        true,
                                        -1L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new DashboardQuickActionItemResponse(
                                        null, "Cadastrar", "Desc", "POST", "/x", true, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> response.items().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }
}

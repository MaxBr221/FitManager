package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.workout.WorkoutPlanStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@Tag("unit")
class DashboardStudentsServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-21T11:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private DashboardStudentsQueryRepository queryRepository;
    private DashboardStudentsService service;
    private AcademyScope proScope;
    private AcademyScope studentScope;

    @BeforeEach
    void setUp() {
        queryRepository = mock(DashboardStudentsQueryRepository.class);
        service = new DashboardStudentsService(queryRepository, FIXED_CLOCK);
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    }

    @Test
    void attachesBatchedCountsAndComputesValidityWindow() {
        DashboardStudentsQuery query = new DashboardStudentsQuery(null, null, null, 0, 20);
        UUID s1Id = UUID.fromString("22222222-2222-2222-2222-222222222221");
        UUID s2Id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID plan1Id = UUID.fromString("33333333-3333-3333-3333-333333333331");

        DashboardStudentRowProjection r1 =
                new DashboardStudentRowProjection(
                        s1Id,
                        "Ana",
                        "ana@fit.com",
                        true,
                        UserStatus.ACTIVE,
                        plan1Id,
                        "Hipertrofia",
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31),
                        Instant.parse("2026-12-01T10:00:00Z"));
        DashboardStudentRowProjection r2 =
                new DashboardStudentRowProjection(
                        s2Id,
                        "Bruno",
                        "bruno@fit.com",
                        true,
                        UserStatus.ACTIVE,
                        null,
                        null,
                        null,
                        null,
                        null);

        when(queryRepository.searchStudents(ACADEMY_ID, query))
                .thenReturn(new PageImpl<>(List.of(r1, r2), PageRequest.of(0, 20), 2));
        when(queryRepository.countPlansByStudentIdsAndStatuses(ACADEMY_ID, List.of(s1Id, s2Id)))
                .thenReturn(
                        List.of(
                                new DashboardPlanStatusCountProjection(
                                        s1Id, WorkoutPlanStatus.ARCHIVED, 3),
                                new DashboardPlanStatusCountProjection(
                                        s2Id, WorkoutPlanStatus.DRAFT, 2)));

        DashboardStudentsPageResponse response = service.list(proScope, query);

        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.items()).hasSize(2);

        DashboardStudentOverviewItemResponse item1 = response.items().get(0);
        assertThat(item1.studentId()).isEqualTo(s1Id);
        assertThat(item1.currentPlan()).isNotNull();
        assertThat(item1.currentPlan().id()).isEqualTo(plan1Id);
        assertThat(item1.currentPlan().inValidityWindow()).isTrue();
        assertThat(item1.draftPlansCount()).isZero();
        assertThat(item1.archivedPlansCount()).isEqualTo(3);

        DashboardStudentOverviewItemResponse item2 = response.items().get(1);
        assertThat(item2.studentId()).isEqualTo(s2Id);
        assertThat(item2.currentPlan()).isNull();
        assertThat(item2.draftPlansCount()).isEqualTo(2);
        assertThat(item2.archivedPlansCount()).isZero();

        verify(queryRepository, times(1))
                .countPlansByStudentIdsAndStatuses(ACADEMY_ID, List.of(s1Id, s2Id));
    }

    @Test
    void skipsCountQueryOnEmptyPageAndEvaluatesValidityBoundaries() {
        DashboardStudentsQuery query = new DashboardStudentsQuery(null, null, null, 0, 20);
        when(queryRepository.searchStudents(ACADEMY_ID, query))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        DashboardStudentsPageResponse empty = service.list(proScope, query);
        assertThat(empty.items()).isEmpty();
        verify(queryRepository, times(0))
                .countPlansByStudentIdsAndStatuses(ACADEMY_ID, List.of());

        UUID futureId = UUID.fromString("22222222-2222-2222-2222-222222222223");
        UUID expiredId = UUID.fromString("22222222-2222-2222-2222-222222222224");
        UUID openId = UUID.fromString("22222222-2222-2222-2222-222222222225");
        LocalDate today = LocalDate.of(2026, 12, 21);
        DashboardStudentRowProjection future =
                new DashboardStudentRowProjection(
                        futureId,
                        "Futura",
                        "f@fit.com",
                        true,
                        UserStatus.ACTIVE,
                        UUID.randomUUID(),
                        "F",
                        today.plusDays(1),
                        null,
                        FIXED_NOW);
        DashboardStudentRowProjection expired =
                new DashboardStudentRowProjection(
                        expiredId,
                        "Expirada",
                        "e@fit.com",
                        true,
                        UserStatus.ACTIVE,
                        UUID.randomUUID(),
                        "E",
                        null,
                        today.minusDays(1),
                        FIXED_NOW);
        DashboardStudentRowProjection openEnded =
                new DashboardStudentRowProjection(
                        openId,
                        "Aberta",
                        "o@fit.com",
                        true,
                        UserStatus.ACTIVE,
                        UUID.randomUUID(),
                        "O",
                        null,
                        null,
                        FIXED_NOW);
        when(queryRepository.searchStudents(ACADEMY_ID, query))
                .thenReturn(new PageImpl<>(List.of(future, expired, openEnded), PageRequest.of(0, 20), 3));
        when(queryRepository.countPlansByStudentIdsAndStatuses(
                        ACADEMY_ID, List.of(futureId, expiredId, openId)))
                .thenReturn(List.of());

        DashboardStudentsPageResponse boundaries = service.list(proScope, query);
        assertThat(boundaries.items().get(0).currentPlan().inValidityWindow()).isFalse();
        assertThat(boundaries.items().get(1).currentPlan().inValidityWindow()).isFalse();
        assertThat(boundaries.items().get(2).currentPlan().inValidityWindow()).isTrue();
    }

    @Test
    void rejectsNonProfessionalWithoutTouchingRepository() {
        DashboardStudentsQuery query = new DashboardStudentsQuery(null, null, null, 0, 20);
        assertThatThrownBy(() -> service.list(studentScope, query))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(queryRepository);
    }
}

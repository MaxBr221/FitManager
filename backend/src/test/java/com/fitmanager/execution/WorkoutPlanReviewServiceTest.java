package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutPlanReviewServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private WorkoutPlanReviewQueryRepository reviewQueryRepository;
    private WorkoutPlanReviewService service;
    private AcademyScope proScope;
    private AcademyScope studentScope;

    @BeforeEach
    void setUp() {
        reviewQueryRepository = mock(WorkoutPlanReviewQueryRepository.class);
        service = new WorkoutPlanReviewService(reviewQueryRepository, FIXED_CLOCK);
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    }

    @Test
    void returnsEvaluatedAlertsForAuthorizedProfessional() {
        UUID planId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID studentId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        WorkoutPlanReviewProjection proj =
                new WorkoutPlanReviewProjection(
                        planId,
                        "Hipertrofia",
                        studentId,
                        "Ana",
                        "ana@fit.com",
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 12, 15),
                        FIXED_NOW.minus(Duration.ofDays(49)),
                        12,
                        FIXED_NOW.minus(Duration.ofDays(3)));
        when(reviewQueryRepository.findReleasedPlanCandidates(ACADEMY_ID))
                .thenReturn(List.of(proj));

        WorkoutPlanReviewPageResponse response =
                service.listAlerts(proScope, WorkoutPlanReviewQuery.defaults());

        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.items().get(0).primaryReason())
                .isEqualTo(WorkoutPlanReviewReason.EXPIRED);
        assertThat(response.items().get(0).reasons())
                .containsExactly(
                        WorkoutPlanReviewReason.EXPIRED, WorkoutPlanReviewReason.STALE_AGE);
        verify(reviewQueryRepository).findReleasedPlanCandidates(ACADEMY_ID);
    }

    @Test
    void rejectsNonProfessionalScopes() {
        WorkoutPlanReviewQuery defaults = WorkoutPlanReviewQuery.defaults();
        assertThatThrownBy(() -> service.listAlerts(studentScope, defaults))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.listAlerts(null, defaults))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(reviewQueryRepository);
    }
}

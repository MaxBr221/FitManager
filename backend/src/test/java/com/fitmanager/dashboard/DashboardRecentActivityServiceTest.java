package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.ExecutedExercise;
import com.fitmanager.execution.ExecutedExerciseRepository;
import com.fitmanager.execution.ExecutedSet;
import com.fitmanager.execution.ExecutedSetRepository;
import com.fitmanager.execution.WorkoutSessionStatus;
import java.math.BigDecimal;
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
class DashboardRecentActivityServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-21T16:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EXERCISE_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private DashboardRecentActivityQueryRepository queryRepository;
    private ExecutedExerciseRepository executedExerciseRepository;
    private ExecutedSetRepository executedSetRepository;
    private DashboardRecentActivityService service;
    private AcademyScope proScope;
    private AcademyScope studentScope;

    @BeforeEach
    void setUp() {
        queryRepository = mock(DashboardRecentActivityQueryRepository.class);
        executedExerciseRepository = mock(ExecutedExerciseRepository.class);
        executedSetRepository = mock(ExecutedSetRepository.class);
        service =
                new DashboardRecentActivityService(
                        queryRepository,
                        executedExerciseRepository,
                        executedSetRepository,
                        FIXED_CLOCK);
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    }

    @Test
    void loadsRecentActivityWithBatchedSummariesAndSkipsQueriesWhenEmpty() {
        DashboardRecentActivityQuery query = DashboardRecentActivityQuery.defaults();
        Instant cutoff = Instant.parse("2026-12-14T16:00:00Z");

        UUID s1Id = UUID.fromString("33333333-3333-3333-3333-333333333331");
        UUID s2Id = UUID.fromString("33333333-3333-3333-3333-333333333332");
        UUID stId = UUID.fromString("44444444-4444-4444-4444-444444444444");
        UUID planId = UUID.fromString("55555555-5555-5555-5555-555555555555");

        DashboardRecentActivityRowProjection r1 =
                new DashboardRecentActivityRowProjection(
                        s1Id,
                        stId,
                        "Ana",
                        planId,
                        "Hipertrofia A",
                        WorkoutSessionStatus.COMPLETED,
                        FIXED_NOW.minusSeconds(3600),
                        FIXED_NOW.minusSeconds(1800),
                        null);
        DashboardRecentActivityRowProjection r2 =
                new DashboardRecentActivityRowProjection(
                        s2Id,
                        stId,
                        "Ana",
                        null,
                        null,
                        WorkoutSessionStatus.IN_PROGRESS,
                        FIXED_NOW.minusSeconds(600),
                        null,
                        null);

        ExecutedExercise ex1 =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, s1Id, EXERCISE_ID, 1, null, FIXED_NOW.minusSeconds(3000));
        ex1.markCompleted(FIXED_NOW.minusSeconds(2000));
        ExecutedSet set1 =
                ExecutedSet.create(
                        ACADEMY_ID,
                        ex1.getId(),
                        1,
                        10,
                        new BigDecimal("40.00"),
                        true,
                        null,
                        FIXED_NOW.minusSeconds(2500));

        when(queryRepository.findRecentSessions(ACADEMY_ID, cutoff, query))
                .thenReturn(List.of(r2, r1));
        when(executedExerciseRepository.findAllByWorkoutSessionIdInAndAcademyId(
                        List.of(s2Id, s1Id), ACADEMY_ID))
                .thenReturn(List.of(ex1));
        when(executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                        List.of(ex1.getId()), ACADEMY_ID))
                .thenReturn(List.of(set1));

        DashboardRecentActivityResponse response = service.list(proScope, query);

        assertThat(response.daysWindow()).isEqualTo(7);
        assertThat(response.cutoffAt()).isEqualTo(cutoff);
        assertThat(response.limit()).isEqualTo(10);
        assertThat(response.items()).hasSize(2);
        assertThat(response.items().get(0).sessionId()).isEqualTo(s2Id);
        assertThat(response.items().get(0).workoutPlanId()).isNull();
        assertThat(response.items().get(0).summary().completedSetsCount()).isZero();
        assertThat(response.items().get(1).sessionId()).isEqualTo(s1Id);
        assertThat(response.items().get(1).workoutPlanTitle()).isEqualTo("Hipertrofia A");
        assertThat(response.items().get(1).summary().extraExercisesCount()).isEqualTo(1);
        assertThat(response.items().get(1).summary().totalVolumeKg())
                .isEqualByComparingTo("400.00");

        verify(executedExerciseRepository, times(1))
                .findAllByWorkoutSessionIdInAndAcademyId(List.of(s2Id, s1Id), ACADEMY_ID);
        verify(executedSetRepository, times(1))
                .findAllByExecutedExerciseIdInAndAcademyId(List.of(ex1.getId()), ACADEMY_ID);

        clearInvocations(executedExerciseRepository, executedSetRepository);
        when(queryRepository.findRecentSessions(ACADEMY_ID, cutoff, query)).thenReturn(List.of());
        DashboardRecentActivityResponse empty = service.list(proScope, query);
        assertThat(empty.items()).isEmpty();
        verifyNoInteractions(executedExerciseRepository, executedSetRepository);

        clearInvocations(executedExerciseRepository, executedSetRepository);
        when(queryRepository.findRecentSessions(ACADEMY_ID, cutoff, query)).thenReturn(List.of(r2));
        when(executedExerciseRepository.findAllByWorkoutSessionIdInAndAcademyId(
                        List.of(s2Id), ACADEMY_ID))
                .thenReturn(List.of());
        DashboardRecentActivityResponse withoutExercises = service.list(proScope, query);
        assertThat(withoutExercises.items()).hasSize(1);
        assertThat(withoutExercises.items().get(0).summary().completedSetsCount()).isZero();
        assertThat(withoutExercises.items().get(0).summary().totalVolumeKg()).isNull();
        verify(executedExerciseRepository, times(1))
                .findAllByWorkoutSessionIdInAndAcademyId(List.of(s2Id), ACADEMY_ID);
        verifyNoInteractions(executedSetRepository);
    }

    @Test
    void rejectsNonProfessionalScopesAndNullQueryWithoutTouchingRepositories() {
        DashboardRecentActivityQuery query = DashboardRecentActivityQuery.defaults();
        assertThatThrownBy(() -> service.list(studentScope, query))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(null, query))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(proScope, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(queryRepository, executedExerciseRepository, executedSetRepository);
    }
}

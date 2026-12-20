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
import java.time.Instant;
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
class InactiveStudentsServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T18:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private WorkoutSessionRepository workoutSessionRepository;
    private InactiveStudentsService service;
    private AcademyScope proScope;
    private AcademyScope studentScope;

    @BeforeEach
    void setUp() {
        workoutSessionRepository = mock(WorkoutSessionRepository.class);
        service = new InactiveStudentsService(workoutSessionRepository, FIXED_CLOCK);
        proScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
        studentScope = new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    }

    @Test
    void mapsNeverTrainedAndDaysSinceLastSessionUsingFixedClock() {
        InactiveStudentsQuery query = new InactiveStudentsQuery(14, 0, 20);
        Instant expectedCutoff = Instant.parse("2026-12-06T18:00:00Z");

        UUID s1Id = UUID.fromString("22222222-2222-2222-2222-222222222221");
        UUID s2Id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Instant reg = Instant.parse("2026-11-01T10:00:00Z");
        Instant lastTrained = Instant.parse("2026-12-05T17:59:59Z"); // 15 dias completos antes de FIXED_NOW

        InactiveStudentProjection never =
                new InactiveStudentProjection(s1Id, "Ana", "ana@fit.com", reg, null);
        InactiveStudentProjection stale =
                new InactiveStudentProjection(s2Id, "Bruno", "bruno@fit.com", reg, lastTrained);

        when(workoutSessionRepository.findInactiveStudents(ACADEMY_ID, expectedCutoff, query))
                .thenReturn(new PageImpl<>(List.of(never, stale), PageRequest.of(0, 20), 2));

        InactiveStudentsPageResponse response = service.list(proScope, query);

        assertThat(response.daysThreshold()).isEqualTo(14);
        assertThat(response.cutoffAt()).isEqualTo(expectedCutoff);
        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.items()).hasSize(2);

        InactiveStudentItemResponse item1 = response.items().get(0);
        assertThat(item1.studentId()).isEqualTo(s1Id);
        assertThat(item1.neverTrained()).isTrue();
        assertThat(item1.lastSessionStartedAt()).isNull();
        assertThat(item1.daysSinceLastSession()).isNull();

        InactiveStudentItemResponse item2 = response.items().get(1);
        assertThat(item2.studentId()).isEqualTo(s2Id);
        assertThat(item2.neverTrained()).isFalse();
        assertThat(item2.lastSessionStartedAt()).isEqualTo(lastTrained);
        assertThat(item2.daysSinceLastSession()).isEqualTo(15);

        verify(workoutSessionRepository).findInactiveStudents(ACADEMY_ID, expectedCutoff, query);
    }

    @Test
    void enforcesProfessionalRoleScope() {
        InactiveStudentsQuery query = new InactiveStudentsQuery(14, 0, 20);
        assertThatThrownBy(() -> service.list(studentScope, query))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(null, query))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(workoutSessionRepository);
    }
}

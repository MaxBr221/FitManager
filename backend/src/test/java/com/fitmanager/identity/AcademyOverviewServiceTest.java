package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AcademyOverviewServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-06T17:00:00Z");

    private final AcademyRepository academyRepository = mock(AcademyRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private final AcademyOverviewService service =
            new AcademyOverviewService(academyRepository, membershipRepository, clock);

    @Test
    void aggregatesRoleSummariesAndAcademyDetailsDeterministically() {
        Academy academy =
                Academy.create(
                        "FitManager Centro",
                        "centro@fitmanager.com",
                        "+55 11 99999-0000",
                        "Av. Paulista, 1000",
                        FIXED_NOW.minusSeconds(3600));
        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        when(academyRepository.findById(academy.getId())).thenReturn(Optional.of(academy));
        when(membershipRepository.aggregateByAcademyId(academy.getId()))
                .thenReturn(
                        List.of(
                                new MembershipAggregateRow(
                                        MembershipRole.PROFESSIONAL, true, UserStatus.ACTIVE, 2),
                                new MembershipAggregateRow(
                                        MembershipRole.PROFESSIONAL,
                                        true,
                                        UserStatus.PENDING_ACTIVATION,
                                        1),
                                new MembershipAggregateRow(
                                        MembershipRole.PROFESSIONAL, false, UserStatus.ACTIVE, 1),
                                new MembershipAggregateRow(
                                        MembershipRole.PROFESSIONAL,
                                        false,
                                        UserStatus.PENDING_ACTIVATION,
                                        1),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT, true, UserStatus.ACTIVE, 4),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT,
                                        true,
                                        UserStatus.PENDING_ACTIVATION,
                                        2),
                                new MembershipAggregateRow(
                                        MembershipRole.STUDENT, false, UserStatus.INACTIVE, 1)));

        AcademyOverviewResponse overview = service.getOverviewInAcademy(professionalScope);

        assertThat(overview.academy().id()).isEqualTo(academy.getId());
        assertThat(overview.academy().name()).isEqualTo("FitManager Centro");
        assertThat(overview.academy().email()).isEqualTo("centro@fitmanager.com");
        assertThat(overview.academy().active()).isTrue();
        assertThat(overview.professionals()).isEqualTo(new RoleMembershipSummary(5, 3, 2, 1));
        assertThat(overview.students()).isEqualTo(new RoleMembershipSummary(7, 6, 1, 2));
        assertThat(overview.generatedAt()).isEqualTo(FIXED_NOW);

        when(membershipRepository.aggregateByAcademyId(academy.getId())).thenReturn(List.of());
        academy.deactivate(FIXED_NOW.minusSeconds(60));

        AcademyOverviewResponse historicalEmpty =
                service.getOverviewByPlatformAdmin(true, academy.getId());
        assertThat(historicalEmpty.academy().active()).isFalse();
        assertThat(historicalEmpty.professionals()).isEqualTo(new RoleMembershipSummary(0, 0, 0, 0));
        assertThat(historicalEmpty.students()).isEqualTo(new RoleMembershipSummary(0, 0, 0, 0));
        assertThat(historicalEmpty.generatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void enforcesRoleGuardsAndThrowsNotFoundWhenAcademyIsMissing() {
        UUID academyId = UUID.randomUUID();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        assertThatThrownBy(() -> service.getOverviewInAcademy(studentScope))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage(
                        "Apenas profissionais ativos da academia podem consultar a visão"
                                + " administrativa.");
        assertThatThrownBy(() -> service.getOverviewByPlatformAdmin(false, academyId))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(academyRepository, membershipRepository);

        UUID missingAcademyId = UUID.randomUUID();
        when(academyRepository.findById(missingAcademyId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOverviewByPlatformAdmin(true, missingAcademyId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Academia não encontrada.");

        AcademyScope orphanProfessionalScope =
                new AcademyScope(missingAcademyId, Set.of(MembershipRole.PROFESSIONAL));
        assertThatThrownBy(() -> service.getOverviewInAcademy(orphanProfessionalScope))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Academia não encontrada.");
    }
}

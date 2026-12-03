package com.fitmanager.common.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AcademyScopeResolverTest {

    private static final UUID ACADEMY_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ACADEMY_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ACADEMY_C = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    void rejectsWithForbiddenWhenUserHasNoMemberships() {
        assertThatThrownBy(() -> AcademyScopeResolver.resolve(List.of(), null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Usuário não possui vínculo ativo com nenhuma academia.");
    }

    @Test
    void rejectsWithForbiddenWhenAllMembershipsAreInactive() {
        List<AcademyMembership> memberships =
                List.of(new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, false));

        assertThatThrownBy(() -> AcademyScopeResolver.resolve(memberships, ACADEMY_A))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Usuário não possui vínculo ativo com nenhuma academia.");
    }

    @Test
    void resolvesSoleActiveAcademyAutomaticallyWhenNoSelectionIsSent() {
        List<AcademyMembership> memberships =
                List.of(
                        new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, true),
                        new AcademyMembership(ACADEMY_B, MembershipRole.STUDENT, false));

        AcademyScope scope = AcademyScopeResolver.resolve(memberships, null);

        assertThat(scope.academyId()).isEqualTo(ACADEMY_A);
        assertThat(scope.roles()).containsExactly(MembershipRole.PROFESSIONAL);
        assertThat(scope.hasRole(MembershipRole.PROFESSIONAL)).isTrue();
        assertThat(scope.hasRole(MembershipRole.STUDENT)).isFalse();
    }

    @Test
    void aggregatesMultipleActiveRolesInSameAcademyWithoutRequiringExplicitSelection() {
        List<AcademyMembership> memberships =
                List.of(
                        new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, true),
                        new AcademyMembership(ACADEMY_A, MembershipRole.STUDENT, true));

        AcademyScope scope = AcademyScopeResolver.resolve(memberships, null);

        assertThat(scope.academyId()).isEqualTo(ACADEMY_A);
        assertThat(scope.roles())
                .containsExactlyInAnyOrder(MembershipRole.PROFESSIONAL, MembershipRole.STUDENT);
    }

    @Test
    void resolvesSingleActiveAcademyWhenRequestedAcademyMatches() {
        List<AcademyMembership> memberships =
                List.of(new AcademyMembership(ACADEMY_A, MembershipRole.STUDENT, true));

        AcademyScope scope = AcademyScopeResolver.resolve(memberships, ACADEMY_A);

        assertThat(scope.academyId()).isEqualTo(ACADEMY_A);
        assertThat(scope.roles()).containsExactly(MembershipRole.STUDENT);
    }

    @Test
    void rejectsWithForbiddenWhenRequestedAcademyDiffersFromActiveMembership() {
        List<AcademyMembership> memberships =
                List.of(new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, true));

        assertThatThrownBy(() -> AcademyScopeResolver.resolve(memberships, ACADEMY_B))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Acesso negado à academia selecionada.");
    }

    @Test
    void rejectsWithBusinessRuleWhenMultipleActiveAcademiesLackExplicitSelection() {
        List<AcademyMembership> memberships =
                List.of(
                        new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, true),
                        new AcademyMembership(ACADEMY_B, MembershipRole.PROFESSIONAL, true));

        assertThatThrownBy(() -> AcademyScopeResolver.resolve(memberships, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "Seleção explícita da academia ativa é obrigatória quando há múltiplos vínculos ativos.");
    }

    @Test
    void resolvesSelectedAcademyWhenUserHasMultipleActiveMemberships() {
        List<AcademyMembership> memberships =
                List.of(
                        new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, true),
                        new AcademyMembership(ACADEMY_B, MembershipRole.STUDENT, true));

        AcademyScope scope = AcademyScopeResolver.resolve(memberships, ACADEMY_B);

        assertThat(scope.academyId()).isEqualTo(ACADEMY_B);
        assertThat(scope.roles()).containsExactly(MembershipRole.STUDENT);
    }

    @Test
    void rejectsWithForbiddenWhenRequestedAcademyIsInactiveAmongMultipleActiveMemberships() {
        List<AcademyMembership> memberships =
                List.of(
                        new AcademyMembership(ACADEMY_A, MembershipRole.PROFESSIONAL, true),
                        new AcademyMembership(ACADEMY_B, MembershipRole.PROFESSIONAL, false),
                        new AcademyMembership(ACADEMY_C, MembershipRole.STUDENT, true));

        assertThatThrownBy(() -> AcademyScopeResolver.resolve(memberships, ACADEMY_B))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Acesso negado à academia selecionada.");
    }
}

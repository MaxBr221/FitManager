package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyMembership;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.AcademyScopeResolver;
import com.fitmanager.common.tenancy.MembershipRole;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class UserIdentityTest {

    @Test
    void createsPendingActivationUserWithNormalizedEmailAndWithoutPasswordHash() {
        User user =
                User.createPendingActivation(
                        "  Ana Paula  ", "  Ana.Paula@FitManager.COM  ", false);

        assertThat(user.getId()).isNotNull();
        assertThat(user.getName()).isEqualTo("Ana Paula");
        assertThat(user.getEmail()).isEqualTo("ana.paula@fitmanager.com");
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_ACTIVATION);
        assertThat(user.getPasswordHash()).isNull();
        assertThat(user.isActive()).isFalse();
        assertThat(user.isPlatformAdmin()).isFalse();
        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();
    }

    @Test
    void createsActiveUserRequiresNonBlankPasswordHash() {
        assertThatThrownBy(
                        () -> User.createActive("Carlos", "carlos@fitmanager.com", "   ", false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha é obrigatório para conta ativa.");

        User user =
                User.createActive("Carlos Silva", "carlos@fitmanager.com", "$2a$10$hash", true);

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.isActive()).isTrue();
        assertThat(user.isPlatformAdmin()).isTrue();
        assertThat(user.getPasswordHash()).isEqualTo("$2a$10$hash");
    }

    @Test
    void activatesPendingUserDeactivatesPreservingDataAndRejectsReactivationWithoutPassword() {
        User pending = User.createPendingActivation("Beatriz", "bia@fitmanager.com", false);

        assertThatThrownBy(pending::reactivate)
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta pendente de ativação precisa definir senha antes de ser ativada.");

        assertThatThrownBy(() -> pending.activateWithPasswordHash(" "))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha é obrigatório para ativar a conta.");

        pending.activateWithPasswordHash("$2a$10$encoded");
        assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(pending.isActive()).isTrue();

        pending.deactivate();
        assertThat(pending.getStatus()).isEqualTo(UserStatus.INACTIVE);
        assertThat(pending.isActive()).isFalse();
        assertThat(pending.getEmail()).isEqualTo("bia@fitmanager.com");
        assertThat(pending.getPasswordHash()).isEqualTo("$2a$10$encoded");

        pending.reactivate();
        assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(pending.isActive()).isTrue();
    }

    @Test
    void tracksMembershipActivationLifecycleAndIntegratesWithAcademyScopeResolver() {
        User user = User.createActive("Rafael", "rafael@fitmanager.com", "$2a$10$hash", false);
        Academy academyA = Academy.create("Academia Centro");
        Academy academyB = Academy.create("Academia Bairro");

        UserAcademyMembership profA =
                UserAcademyMembership.grant(user, academyA, MembershipRole.PROFESSIONAL);
        UserAcademyMembership studentA =
                UserAcademyMembership.grant(user, academyA, MembershipRole.STUDENT);
        UserAcademyMembership profB =
                UserAcademyMembership.grant(user, academyB, MembershipRole.PROFESSIONAL);

        profB.deactivate();
        assertThat(profB.isActive()).isFalse();
        assertThat(profB.getDeactivatedAt()).isNotNull();

        List<AcademyMembership> activeTenancyMemberships =
                List.of(profA, studentA, profB).stream()
                        .map(UserAcademyMembership::toTenancyMembership)
                        .toList();

        AcademyScope scope = AcademyScopeResolver.resolve(activeTenancyMemberships, null);
        assertThat(scope.academyId()).isEqualTo(academyA.getId());
        assertThat(scope.roles())
                .containsExactlyInAnyOrder(MembershipRole.PROFESSIONAL, MembershipRole.STUDENT);

        profB.reactivate();
        assertThat(profB.isActive()).isTrue();
        assertThat(profB.getDeactivatedAt()).isNull();

        academyA.deactivate();
        List<AcademyMembership> afterAcademyDeactivation =
                List.of(profA, studentA).stream()
                        .map(UserAcademyMembership::toTenancyMembership)
                        .toList();

        assertThatThrownBy(() -> AcademyScopeResolver.resolve(afterAcademyDeactivation, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Usuário não possui vínculo ativo com nenhuma academia.");
    }
}

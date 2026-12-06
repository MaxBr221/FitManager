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
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class UserIdentityTest {

    @Test
    void createsPendingActivationUserWithNormalizedEmailAndWithoutPasswordHash() {
        assertThatThrownBy(() -> User.normalizeEmail("invalido"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail deve ser válido.");
        assertThatThrownBy(() -> User.normalizeEmail("contato@localhost"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail deve ser válido.");
        assertThatThrownBy(() -> User.normalizeEmail("a@.com"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail deve ser válido.");

        Instant createdAt = Instant.parse("2026-12-03T09:00:00Z");
        User user =
                User.createPendingActivation(
                        "  Ana Paula  ", "  Ana.Paula@FitManager.COM  ", false, createdAt);
        assertThat(user.getCreatedAt()).isEqualTo(createdAt);
        assertThat(user.getUpdatedAt()).isEqualTo(createdAt);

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
        assertThatThrownBy(
                        () ->
                                User.createActive(
                                        "Carlos", "carlos@fitmanager.com", "SenhaTextoPuro!", false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");

        User user =
                User.createActive(
                        "Carlos Silva",
                        "carlos@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.isActive()).isTrue();
        assertThat(user.isPlatformAdmin()).isTrue();
        assertThat(user.getPasswordHash()).isEqualTo(TestPasswordHashes.VALID_BCRYPT_HASH);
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
        assertThatThrownBy(() -> pending.activateWithPasswordHash("SenhaEmTextoPuro!"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");

        pending.activateWithPasswordHash(TestPasswordHashes.ALTERNATE_BCRYPT_HASH);
        assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(pending.isActive()).isTrue();

        Instant renamedAt = Instant.parse("2026-12-03T11:30:00Z");
        pending.rename("  Beatriz Almeida  ", renamedAt);
        assertThat(pending.getName()).isEqualTo("Beatriz Almeida");
        assertThat(pending.getUpdatedAt()).isEqualTo(renamedAt);

        pending.deactivate();
        assertThat(pending.getStatus()).isEqualTo(UserStatus.INACTIVE);
        assertThat(pending.isActive()).isFalse();
        assertThat(pending.getEmail()).isEqualTo("bia@fitmanager.com");
        assertThat(pending.getPasswordHash()).isEqualTo(TestPasswordHashes.ALTERNATE_BCRYPT_HASH);

        pending.reactivate();
        assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(pending.isActive()).isTrue();
    }

    @Test
    void tracksMembershipActivationLifecycleAndIntegratesWithAcademyScopeResolver() {
        User user =
                User.createActive(
                        "Rafael",
                        "rafael@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        Academy academyA = Academy.create("Academia Centro");
        Academy academyB = Academy.create("Academia Bairro");

        UserAcademyMembership profA =
                UserAcademyMembership.grant(user, academyA, MembershipRole.PROFESSIONAL);
        UserAcademyMembership studentA =
                UserAcademyMembership.grant(user, academyA, MembershipRole.STUDENT);
        UserAcademyMembership profB =
                UserAcademyMembership.grant(
                        user,
                        academyB,
                        MembershipRole.PROFESSIONAL,
                        Instant.parse("2026-12-03T10:00:00Z"));
        assertThat(profB.getCreatedAt()).isEqualTo(Instant.parse("2026-12-03T10:00:00Z"));

        Instant deactivatedAt = Instant.parse("2026-12-03T11:00:00Z");
        profB.deactivate(deactivatedAt);
        assertThat(profB.isActive()).isFalse();
        assertThat(profB.getDeactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(profB.getUpdatedAt()).isEqualTo(deactivatedAt);

        profB.deactivate(deactivatedAt.plusSeconds(60));
        assertThat(profB.getDeactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(profB.getUpdatedAt()).isEqualTo(deactivatedAt);

        List<AcademyMembership> activeTenancyMemberships =
                List.of(profA, studentA, profB).stream()
                        .map(UserAcademyMembership::toTenancyMembership)
                        .toList();

        AcademyScope scope = AcademyScopeResolver.resolve(activeTenancyMemberships, null);
        assertThat(scope.academyId()).isEqualTo(academyA.getId());
        assertThat(scope.roles())
                .containsExactlyInAnyOrder(MembershipRole.PROFESSIONAL, MembershipRole.STUDENT);

        Instant reactivatedAt = Instant.parse("2026-12-03T12:00:00Z");
        profB.reactivate(reactivatedAt);
        assertThat(profB.isActive()).isTrue();
        assertThat(profB.getDeactivatedAt()).isNull();
        assertThat(profB.getUpdatedAt()).isEqualTo(reactivatedAt);

        profB.reactivate(reactivatedAt.plusSeconds(30));
        assertThat(profB.isActive()).isTrue();
        assertThat(profB.getUpdatedAt()).isEqualTo(reactivatedAt);

        Instant touchedAt = Instant.parse("2026-12-03T12:30:00Z");
        profB.markUpdated(touchedAt);
        assertThat(profB.getUpdatedAt()).isEqualTo(touchedAt);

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

package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyPlanLimitService;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.audit.AuditOrigin;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.support.TestPasswordHashes;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@Tag("unit")
class AccessProvisioningServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-03T15:00:00Z");
    private static final Duration TTL = Duration.ofHours(48);
    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000003");

    private final AdministrativeAuditService auditService = mock(AdministrativeAuditService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AcademyRepository academyRepository = mock(AcademyRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final ActivationTokenRepository activationTokenRepository =
            mock(ActivationTokenRepository.class);
    private final AcademyPlanLimitService planLimitService = mock(AcademyPlanLimitService.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private final AccessProvisioningService service =
            new AccessProvisioningService(
                    userRepository,
                    academyRepository,
                    membershipRepository,
                    activationTokenRepository,
                    new AuthProperties(
                            TTL,
                            "fitmanager-test-jwt-secret-key-min-32-bytes-long",
                            Duration.ofHours(1),
                            "fitmanager-api"),
                    auditService,
                    planLimitService,
                    clock);

    @Test
    void provisionsNewPendingUserWithHashedActivationTokenWhenCalledByAcademyProfessional()
            throws Exception {
        Academy academy = Academy.create("FitManager Centro");
        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        when(academyRepository.findById(academy.getId())).thenReturn(Optional.of(academy));
        when(userRepository.findByEmailIgnoreCase("aluno@fitmanager.com"))
                .thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(membershipRepository.save(any(UserAcademyMembership.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(activationTokenRepository.save(any(ActivationToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ProvisionAccessResult result =
                service.provisionInAcademy(
                        professionalScope, ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Aluno Novo", "  ALUNO@FitManager.com ", MembershipRole.STUDENT));

        assertThat(result.membershipId()).isNotNull();
        assertThat(result.academyId()).isEqualTo(academy.getId());
        assertThat(result.role()).isEqualTo(MembershipRole.STUDENT);
        assertThat(result.userStatus()).isEqualTo(UserStatus.PENDING_ACTIVATION);
        assertThat(result.activationRequired()).isTrue();
        assertThat(result.activationToken()).isNotBlank();
        assertThat(result.expiresAt()).isEqualTo(FIXED_NOW.plus(TTL));
        assertThat(result.toString())
                .contains(result.membershipId().toString())
                .doesNotContain(result.activationToken());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getCreatedAt()).isEqualTo(FIXED_NOW);
        assertThat(userCaptor.getValue().getUpdatedAt()).isEqualTo(FIXED_NOW);

        ArgumentCaptor<ActivationToken> tokenCaptor = ArgumentCaptor.forClass(ActivationToken.class);
        verify(activationTokenRepository).save(tokenCaptor.capture());
        String expectedSha256 =
                HexFormat.of()
                        .formatHex(
                                MessageDigest.getInstance("SHA-256")
                                        .digest(
                                                result.activationToken()
                                                        .getBytes(StandardCharsets.UTF_8)));
        assertThat(tokenCaptor.getValue().getTokenHash())
                .isEqualTo(expectedSha256)
                .isNotEqualTo(result.activationToken());
        verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academy.getId(),
                        result.membershipId(),
                        AdministrativeAction.STUDENT_LINKED);
    }

    @Test
    void rejectsProvisioningFromStudentScopeOrNonPlatformAdmin() {
        UUID academyId = UUID.randomUUID();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        ProvisionAcademyAccessCommand command =
                new ProvisionAcademyAccessCommand(
                        "Convidado", "convidado@fitmanager.com", MembershipRole.STUDENT);

        assertThatThrownBy(() -> service.provisionInAcademy(studentScope, ACTOR_ID, command))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais da academia podem provisionar acessos.");

        assertThatThrownBy(() -> service.provisionByPlatformAdmin(false, ACTOR_ID, academyId, command))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas administrador da plataforma pode provisionar acesso inicial.");
        verifyNoInteractions(auditService);
    }

    @Test
    void allowsPlatformAdminToProvisionInitialProfessionalAccessForActiveAcademy() {
        Academy academy = Academy.create("FitManager Nova");
        when(academyRepository.findById(academy.getId())).thenReturn(Optional.of(academy));
        when(userRepository.findByEmailIgnoreCase("dono@fitmanager.com"))
                .thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(membershipRepository.save(any(UserAcademyMembership.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(activationTokenRepository.save(any(ActivationToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ProvisionAccessResult result =
                service.provisionByPlatformAdmin(
                        true, ACTOR_ID,
                        academy.getId(),
                        new ProvisionAcademyAccessCommand(
                                "Dono Academia",
                                "dono@fitmanager.com",
                                MembershipRole.PROFESSIONAL));

        assertThat(result.membershipId()).isNotNull();
        assertThat(result.activationRequired()).isTrue();
        assertThat(result.role()).isEqualTo(MembershipRole.PROFESSIONAL);
        assertThat(result.activationToken()).isNotBlank();
        verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.PLATFORM_ADMIN,
                        academy.getId(),
                        result.membershipId(),
                        AdministrativeAction.PROFESSIONAL_LINKED);
    }

    @Test
    void rejectsProvisioningWhenAcademyIsMissingOrInactive() {
        UUID missingAcademyId = UUID.randomUUID();
        AcademyScope missingScope =
                new AcademyScope(missingAcademyId, Set.of(MembershipRole.PROFESSIONAL));
        when(academyRepository.findById(missingAcademyId)).thenReturn(Optional.empty());

        ProvisionAcademyAccessCommand command =
                new ProvisionAcademyAccessCommand(
                        "Pessoa", "pessoa@fitmanager.com", MembershipRole.STUDENT);

        assertThatThrownBy(() -> service.provisionInAcademy(missingScope, ACTOR_ID, command))
                .isInstanceOf(ResourceNotFoundException.class);

        Academy inactiveAcademy = Academy.create("Academia Encerrada");
        inactiveAcademy.deactivate();
        AcademyScope inactiveScope =
                new AcademyScope(inactiveAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(academyRepository.findById(inactiveAcademy.getId()))
                .thenReturn(Optional.of(inactiveAcademy));

        assertThatThrownBy(() -> service.provisionInAcademy(inactiveScope, ACTOR_ID, command))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não pode receber novos acessos.");
        verifyNoInteractions(auditService);
    }

    @Test
    void linksExistingActiveUserWithoutIssuingTokenAndRejectsDuplicateOrInactiveUser() {
        Academy academyB = Academy.create("FitManager B");
        AcademyScope scopeB = new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));
        User activeUser =
                User.createActive(
                        "Carlos",
                        "carlos@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);

        when(academyRepository.findById(academyB.getId())).thenReturn(Optional.of(academyB));
        when(userRepository.findByEmailIgnoreCase("carlos@fitmanager.com"))
                .thenReturn(Optional.of(activeUser));
        when(membershipRepository.findByUserIdAndAcademyIdAndRole(
                        activeUser.getId(), academyB.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.empty());
        when(membershipRepository.save(any(UserAcademyMembership.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ProvisionAccessResult linked =
                service.provisionInAcademy(
                        scopeB, ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Carlos", "carlos@fitmanager.com", MembershipRole.PROFESSIONAL));

        assertThat(linked.membershipId()).isNotNull();
        assertThat(linked.userId()).isEqualTo(activeUser.getId());
        assertThat(linked.userStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(linked.activationRequired()).isFalse();
        assertThat(linked.activationToken()).isNull();
        assertThat(linked.expiresAt()).isNull();
        verify(activationTokenRepository, never()).save(any());
        verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyB.getId(),
                        linked.membershipId(),
                        AdministrativeAction.PROFESSIONAL_LINKED);

        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(activeUser, academyB, MembershipRole.STUDENT);
        inactiveMembership.deactivate();
        when(membershipRepository.findByUserIdAndAcademyIdAndRole(
                        activeUser.getId(), academyB.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveMembership));

        ProvisionAccessResult reactivatedMembershipResult =
                service.provisionInAcademy(
                        scopeB, ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Carlos", "carlos@fitmanager.com", MembershipRole.STUDENT));

        assertThat(reactivatedMembershipResult.membershipId()).isEqualTo(inactiveMembership.getId());
        assertThat(reactivatedMembershipResult.activationRequired()).isFalse();
        assertThat(reactivatedMembershipResult.role()).isEqualTo(MembershipRole.STUDENT);
        assertThat(inactiveMembership.isActive()).isTrue();
        assertThat(inactiveMembership.getDeactivatedAt()).isNull();
        assertThat(inactiveMembership.getUpdatedAt()).isEqualTo(FIXED_NOW);
        verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyB.getId(),
                        inactiveMembership.getId(),
                        AdministrativeAction.STUDENT_LINKED);

        UserAcademyMembership duplicate =
                UserAcademyMembership.grant(activeUser, academyB, MembershipRole.PROFESSIONAL);
        when(membershipRepository.findByUserIdAndAcademyIdAndRole(
                        activeUser.getId(), academyB.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(duplicate));

        assertThatThrownBy(
                        () ->
                                service.provisionInAcademy(
                                        scopeB, ACTOR_ID,
                                        new ProvisionAcademyAccessCommand(
                                                "Carlos",
                                                "carlos@fitmanager.com",
                                                MembershipRole.PROFESSIONAL)))
                .isInstanceOf(ConflictException.class);

        User inactiveUser =
                User.createActive(
                        "Inativo",
                        "inativo@fitmanager.com",
                        TestPasswordHashes.ALTERNATE_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        when(userRepository.findByEmailIgnoreCase("inativo@fitmanager.com"))
                .thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(
                        () ->
                                service.provisionInAcademy(
                                        scopeB, ACTOR_ID,
                                        new ProvisionAcademyAccessCommand(
                                                "Inativo",
                                                "inativo@fitmanager.com",
                                                MembershipRole.STUDENT)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode receber novos acessos.");
        verifyNoMoreInteractions(auditService);
    }

    @Test
    void reissuesActivationInviteRevokingPreviousTokensAndHidingUsersOutsideAcademy() {
        Academy academyA = Academy.create("Academia A");
        AcademyScope scopeA = new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        User pendingForeign =
                User.createPendingActivation("Externo", "externo@fitmanager.com", false);

        when(academyRepository.findById(academyA.getId())).thenReturn(Optional.of(academyA));
        when(userRepository.findByEmailIgnoreCase("externo@fitmanager.com"))
                .thenReturn(Optional.of(pendingForeign));
        when(membershipRepository.existsByUserIdAndAcademyIdAndActiveTrue(
                        pendingForeign.getId(), academyA.getId()))
                .thenReturn(false);

        assertThatThrownBy(() -> service.reissueActivationInvite(scopeA, "externo@fitmanager.com"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Usuário não encontrado.");
        verify(activationTokenRepository, never())
                .revokeOpenTokensByUserId(eq(pendingForeign.getId()), any());

        User pendingLocal = User.createPendingActivation("Local", "local@fitmanager.com", false);
        when(userRepository.findByEmailIgnoreCase("local@fitmanager.com"))
                .thenReturn(Optional.of(pendingLocal));
        when(membershipRepository.existsByUserIdAndAcademyIdAndActiveTrue(
                        pendingLocal.getId(), academyA.getId()))
                .thenReturn(true);
        when(activationTokenRepository.save(any(ActivationToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ReissueActivationResult reissued =
                service.reissueActivationInvite(scopeA, "LOCAL@fitmanager.com");

        verify(activationTokenRepository)
                .revokeOpenTokensByUserId(eq(pendingLocal.getId()), eq(FIXED_NOW));
        assertThat(reissued.userId()).isEqualTo(pendingLocal.getId());
        assertThat(reissued.activationToken()).isNotBlank();
        assertThat(reissued.expiresAt()).isEqualTo(FIXED_NOW.plus(TTL));

        UserAcademyMembership pendingMembership =
                UserAcademyMembership.grant(
                        pendingLocal, academyA, MembershipRole.PROFESSIONAL, FIXED_NOW);
        ReissueActivationResult byMembership =
                service.reissueActivationInviteForPendingMembership(pendingMembership);
        assertThat(byMembership.userId()).isEqualTo(pendingLocal.getId());
        assertThat(byMembership.academyId()).isEqualTo(academyA.getId());
        assertThat(byMembership.activationToken()).isNotBlank();

        pendingMembership.deactivate();
        assertThatThrownBy(
                        () -> service.reissueActivationInviteForPendingMembership(pendingMembership))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo inativo não pode receber reemissão de convite.");

        User activeUser =
                User.createActive(
                        "Ativo", "ativo@fitmanager.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(
                        activeUser, academyA, MembershipRole.PROFESSIONAL, FIXED_NOW);
        assertThatThrownBy(
                        () -> service.reissueActivationInviteForPendingMembership(activeMembership))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Convite só pode ser reemitido para conta pendente de ativação.");

        activeUser.deactivate();
        assertThatThrownBy(
                        () -> service.reissueActivationInviteForPendingMembership(activeMembership))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Convite só pode ser reemitido para conta pendente de ativação.");

        Academy inactiveAcademy = Academy.create("Encerrada");
        inactiveAcademy.deactivate();
        UserAcademyMembership membershipInInactiveAcademy =
                UserAcademyMembership.grant(
                        pendingLocal, inactiveAcademy, MembershipRole.PROFESSIONAL, FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                service.reissueActivationInviteForPendingMembership(
                                        membershipInInactiveAcademy))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não pode reemitir convites.");
    }
}

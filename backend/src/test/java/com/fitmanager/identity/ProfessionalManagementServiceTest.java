package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyPlanLimitService;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.audit.AuditOrigin;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

@Tag("unit")
class ProfessionalManagementServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-06T16:00:00Z");
    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");

    private final AdministrativeAuditService auditService = mock(AdministrativeAuditService.class);
    private final AcademyRepository academyRepository = mock(AcademyRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final AccessProvisioningService accessProvisioningService =
            mock(AccessProvisioningService.class);
    private final AcademyPlanLimitService planLimitService = mock(AcademyPlanLimitService.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private final ProfessionalManagementService service =
            new ProfessionalManagementService(
                    academyRepository,
                    membershipRepository,
                    accessProvisioningService,
                    auditService,
                    planLimitService,
                    clock);

    @Test
    void listsAndConsultsProfessionalsWithinAcademyEnforcingAntiEnumerationAndAdminChecks() {
        Academy academy = Academy.create("Academia Centro");
        User ana =
                User.createActive(
                        "Ana Silva",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(ana, academy, MembershipRole.PROFESSIONAL);

        when(academyRepository.findById(academy.getId())).thenReturn(Optional.of(academy));
        when(membershipRepository.findAllWithUserAndAcademyByAcademyIdAndRoleOrderByName(
                        academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(List.of(membership));
        when(membershipRepository.findAllWithUserAndAcademyByAcademyIdAndRoleAndActiveOrderByName(
                        academy.getId(), MembershipRole.PROFESSIONAL, true))
                .thenReturn(List.of(membership));

        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));

        List<ProfessionalResponse> all = service.listInAcademy(professionalScope, null);
        assertThat(all).hasSize(1);
        assertThat(all.getFirst().membershipId()).isEqualTo(membership.getId());
        assertThat(all.getFirst().name()).isEqualTo("Ana Silva");
        assertThat(all.getFirst().email()).isEqualTo("ana@fitmanager.com");
        assertThat(all.getFirst().role()).isEqualTo(MembershipRole.PROFESSIONAL);

        List<ProfessionalResponse> activeOnly =
                service.listByPlatformAdmin(true, academy.getId(), true);
        assertThat(activeOnly).hasSize(1);

        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(membership));

        ProfessionalResponse found =
                service.getByIdInAcademy(professionalScope, membership.getId());
        assertThat(found.userId()).isEqualTo(ana.getId());
        assertThat(found.academyId()).isEqualTo(academy.getId());
        assertThat(found.userStatus()).isEqualTo(UserStatus.ACTIVE);

        assertThatThrownBy(() -> service.listInAcademy(studentScope, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem gerenciar profissionais.");
        assertThatThrownBy(() -> service.getByIdInAcademy(studentScope, membership.getId()))
                .isInstanceOf(ForbiddenException.class);

        UUID foreignOrStudentId = UUID.randomUUID();
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        foreignOrStudentId, academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByIdInAcademy(professionalScope, foreignOrStudentId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Profissional não encontrado.");

        UUID missingAcademyId = UUID.randomUUID();
        when(academyRepository.findById(missingAcademyId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.listByPlatformAdmin(true, missingAcademyId, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Academia não encontrada.");

        assertThatThrownBy(() -> service.listByPlatformAdmin(false, academy.getId(), null))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void updatesProfessionalWithMultiAcademyGuardInactiveGuardsAndReissuesPendingInvites() {
        Academy academy = Academy.create("FitManager Sul");
        User ana =
                User.createActive(
                        "Ana Antiga",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(ana, academy, MembershipRole.PROFESSIONAL);

        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        when(academyRepository.findById(academy.getId())).thenReturn(Optional.of(academy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(membership));
        when(membershipRepository.existsByUserIdAndAcademyIdNot(ana.getId(), academy.getId()))
                .thenReturn(false);

        ProfessionalResponse updated =
                service.updateInAcademy(
                        professionalScope, ACTOR_ID,
                        membership.getId(),
                        new UpdateProfessionalCommand("  Ana Atualizada  "));

        assertThat(updated.name()).isEqualTo("Ana Atualizada");
        assertThat(updated.email()).isEqualTo("ana@fitmanager.com");
        assertThat(updated.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(ana.getUpdatedAt()).isEqualTo(FIXED_NOW);

        when(membershipRepository.existsByUserIdAndAcademyIdNot(ana.getId(), academy.getId()))
                .thenReturn(true);

        assertThatThrownBy(
                        () ->
                                service.updateInAcademy(
                                        professionalScope, ACTOR_ID,
                                        membership.getId(),
                                        new UpdateProfessionalCommand("Outra")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "Não é permitido alterar os dados de usuário vinculado a outra academia.");

        ProfessionalResponse adminUpdated =
                service.updateByPlatformAdmin(
                        true, ACTOR_ID,
                        academy.getId(),
                        membership.getId(),
                        new UpdateProfessionalCommand("Ana Multi Admin"));
        assertThat(adminUpdated.name()).isEqualTo("Ana Multi Admin");

        User pendingUser =
                User.createPendingActivation("Pendente", "pend@fitmanager.com", false, FIXED_NOW);
        UserAcademyMembership pendingMembership =
                UserAcademyMembership.grant(pendingUser, academy, MembershipRole.PROFESSIONAL, FIXED_NOW);
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        pendingMembership.getId(), academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(pendingMembership));
        Instant newExpiresAt = FIXED_NOW.plusSeconds(3600);
        when(accessProvisioningService.reissueActivationInviteForPendingMembership(
                        pendingMembership))
                .thenReturn(
                        new ReissueActivationResult(
                                pendingUser.getId(),
                                academy.getId(),
                                "novo-token-seguro",
                                newExpiresAt));

        ReissueProfessionalInviteResponse reissued =
                service.reissueInviteInAcademy(professionalScope, ACTOR_ID, pendingMembership.getId());
        assertThat(reissued.membershipId()).isEqualTo(pendingMembership.getId());
        assertThat(reissued.userId()).isEqualTo(pendingUser.getId());
        assertThat(reissued.academyId()).isEqualTo(academy.getId());
        assertThat(reissued.userStatus()).isEqualTo(UserStatus.PENDING_ACTIVATION);
        assertThat(reissued.activationToken()).isEqualTo("novo-token-seguro");
        assertThat(reissued.expiresAt()).isEqualTo(newExpiresAt);
        assertThat(reissued.toString())
                .contains(pendingMembership.getId().toString())
                .doesNotContain("novo-token-seguro");

        when(accessProvisioningService.reissueActivationInviteForPendingMembership(membership))
                .thenThrow(
                        new BusinessRuleException(
                                "Convite só pode ser reemitido para conta pendente de ativação."));
        assertThatThrownBy(
                        () -> service.reissueInviteInAcademy(professionalScope, ACTOR_ID, membership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Convite só pode ser reemitido para conta pendente de ativação.");

        pendingMembership.deactivate();
        when(accessProvisioningService.reissueActivationInviteForPendingMembership(
                        pendingMembership))
                .thenThrow(
                        new BusinessRuleException(
                                "Vínculo inativo não pode receber reemissão de convite."));
        assertThatThrownBy(
                        () ->
                                service.updateInAcademy(
                                        professionalScope, ACTOR_ID,
                                        pendingMembership.getId(),
                                        new UpdateProfessionalCommand("Inativo")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo profissional inativo não pode ser editado.");
        assertThatThrownBy(
                        () ->
                                service.reissueInviteByPlatformAdmin(
                                        true, ACTOR_ID, academy.getId(), pendingMembership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo inativo não pode receber reemissão de convite.");

        User inactiveUser =
                User.createActive(
                        "Usuario Desativado",
                        "inativo@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership inactiveUserMembership =
                UserAcademyMembership.grant(
                        inactiveUser, academy, MembershipRole.PROFESSIONAL, FIXED_NOW);
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveUserMembership.getId(),
                        academy.getId(),
                        MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(inactiveUserMembership));
        assertThatThrownBy(
                        () ->
                                service.updateInAcademy(
                                        professionalScope, ACTOR_ID,
                                        inactiveUserMembership.getId(),
                                        new UpdateProfessionalCommand("Novo Nome")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode ser editada.");

        verify(accessProvisioningService, times(2))
                .reissueActivationInviteForPendingMembership(eq(pendingMembership));

        academy.deactivate(FIXED_NOW);
        assertThat(service.getByIdByPlatformAdmin(true, academy.getId(), membership.getId())
                        .name())
                .isEqualTo("Ana Multi Admin");

        assertThatThrownBy(
                        () ->
                                service.updateByPlatformAdmin(
                                        true, ACTOR_ID,
                                        academy.getId(),
                                        membership.getId(),
                                        new UpdateProfessionalCommand("Bloqueado")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar profissionais.");
        doThrow(new BusinessRuleException("Academia inativa não pode reemitir convites."))
                .when(accessProvisioningService)
                .reissueActivationInviteForPendingMembership(membership);
        assertThatThrownBy(
                        () ->
                                service.reissueInviteByPlatformAdmin(
                                        true, ACTOR_ID, academy.getId(), membership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não pode reemitir convites.");
        verify(accessProvisioningService, never()).reissueActivationInvite(any(), any());
    }

    @Test
    void deactivatesAndReactivatesProfessionalsIdempotentlyWithSelfAndStatusGuards() {
        Academy academy = Academy.create("FitManager Norte");
        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        User ana =
                User.createActive(
                        "Ana Paula",
                        "ana.paula@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        ana, academy, MembershipRole.PROFESSIONAL, FIXED_NOW.minusSeconds(120));
        UUID actingOtherUserId = UUID.randomUUID();

        when(academyRepository.findById(academy.getId())).thenReturn(Optional.of(academy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(membership));

        assertThatThrownBy(
                        () ->
                                service.deactivateInAcademy(
                                        professionalScope, ana.getId(), membership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "Não é permitido desativar o próprio vínculo profissional pelo escopo da"
                                + " academia.");
        assertThat(membership.isActive()).isTrue();

        assertThatThrownBy(
                        () ->
                                service.deactivateInAcademy(
                                        studentScope, actingOtherUserId, membership.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                service.deactivateByPlatformAdmin(
                                        false, ACTOR_ID, academy.getId(), membership.getId()))
                .isInstanceOf(ForbiddenException.class);

        UUID foreignMembershipId = UUID.randomUUID();
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        foreignMembershipId, academy.getId(), MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.deactivateInAcademy(
                                        professionalScope, actingOtherUserId, foreignMembershipId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Profissional não encontrado.");

        ProfessionalResponse deactivated =
                service.deactivateInAcademy(
                        professionalScope, actingOtherUserId, membership.getId());
        assertThat(deactivated.active()).isFalse();
        assertThat(deactivated.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(deactivated.updatedAt()).isEqualTo(FIXED_NOW);

        ProfessionalManagementService laterService =
                new ProfessionalManagementService(
                        academyRepository,
                        membershipRepository,
                        accessProvisioningService,
                        auditService,
                        planLimitService,
                        Clock.fixed(FIXED_NOW.plusSeconds(300), ZoneOffset.UTC));

        ProfessionalResponse deactivatedAgain =
                laterService.deactivateByPlatformAdmin(true, ACTOR_ID, academy.getId(), membership.getId());
        assertThat(deactivatedAgain.active()).isFalse();
        assertThat(deactivatedAgain.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(deactivatedAgain.updatedAt()).isEqualTo(FIXED_NOW);

        ProfessionalResponse reactivated =
                service.reactivateInAcademy(professionalScope, ACTOR_ID, membership.getId());
        assertThat(reactivated.active()).isTrue();
        assertThat(reactivated.deactivatedAt()).isNull();
        assertThat(reactivated.updatedAt()).isEqualTo(FIXED_NOW);

        ProfessionalResponse reactivatedAgain =
                laterService.reactivateInAcademy(professionalScope, ACTOR_ID, membership.getId());
        assertThat(reactivatedAgain.active()).isTrue();
        assertThat(reactivatedAgain.deactivatedAt()).isNull();
        assertThat(reactivatedAgain.updatedAt()).isEqualTo(FIXED_NOW);

        ProfessionalResponse adminDeactivated =
                service.deactivateByPlatformAdmin(true, ACTOR_ID, academy.getId(), membership.getId());
        assertThat(adminDeactivated.active()).isFalse();

        ProfessionalResponse adminReactivated =
                service.reactivateByPlatformAdmin(true, ACTOR_ID, academy.getId(), membership.getId());
        assertThat(adminReactivated.active()).isTrue();

        User inactiveUser =
                User.createActive(
                        "Usuario Desativado",
                        "inativo@fitmanager.com",
                        TestPasswordHashes.ALTERNATE_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership inactiveUserMembership =
                UserAcademyMembership.grant(
                        inactiveUser, academy, MembershipRole.PROFESSIONAL, FIXED_NOW.minusSeconds(60));
        inactiveUserMembership.deactivate(FIXED_NOW.minusSeconds(30));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveUserMembership.getId(),
                        academy.getId(),
                        MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(inactiveUserMembership));

        assertThatThrownBy(
                        () ->
                                service.reactivateByPlatformAdmin(
                                        true, ACTOR_ID, academy.getId(), inactiveUserMembership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode ter vínculo profissional reativado.");

        academy.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                service.deactivateByPlatformAdmin(
                                        true, ACTOR_ID, academy.getId(), membership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar profissionais.");
        assertThatThrownBy(
                        () ->
                                service.reactivateByPlatformAdmin(
                                        true, ACTOR_ID, academy.getId(), membership.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar profissionais.");
    }

    @Test
    void recordsAuditEventsOnlyForSuccessfulMutationsWithActorAndOrigin() {
        Academy academy = Academy.create("FitManager Leste");
        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        User pending =
                User.createPendingActivation("Bia Pendente", "bia@fitmanager.com", false, FIXED_NOW);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(pending, academy, MembershipRole.PROFESSIONAL, FIXED_NOW);
        UUID membershipId = membership.getId();
        UUID academyId = academy.getId();

        when(academyRepository.findById(academyId)).thenReturn(Optional.of(academy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipId, academyId, MembershipRole.PROFESSIONAL))
                .thenReturn(Optional.of(membership));
        when(membershipRepository.existsByUserIdAndAcademyIdNot(pending.getId(), academyId))
                .thenReturn(false);
        when(accessProvisioningService.reissueActivationInviteForPendingMembership(membership))
                .thenReturn(
                        new ReissueActivationResult(
                                pending.getId(), academyId, "token", FIXED_NOW.plusSeconds(60)));

        assertThatThrownBy(
                        () ->
                                service.deactivateInAcademy(
                                        professionalScope, pending.getId(), membershipId))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.updateByPlatformAdmin(
                                        false,
                                        ACTOR_ID,
                                        academyId,
                                        membershipId,
                                        new UpdateProfessionalCommand("X")))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(auditService);

        service.updateInAcademy(
                professionalScope, ACTOR_ID, membershipId, new UpdateProfessionalCommand("Bia"));
        service.reissueInviteInAcademy(professionalScope, ACTOR_ID, membershipId);
        service.deactivateInAcademy(professionalScope, ACTOR_ID, membershipId);
        service.reactivateInAcademy(professionalScope, ACTOR_ID, membershipId);
        service.updateByPlatformAdmin(
                true, ACTOR_ID, academyId, membershipId, new UpdateProfessionalCommand("Bia A"));
        service.reissueInviteByPlatformAdmin(true, ACTOR_ID, academyId, membershipId);
        service.deactivateByPlatformAdmin(true, ACTOR_ID, academyId, membershipId);
        service.deactivateByPlatformAdmin(true, ACTOR_ID, academyId, membershipId);
        service.reactivateByPlatformAdmin(true, ACTOR_ID, academyId, membershipId);

        InOrder order = inOrder(auditService);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_UPDATED);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_INVITE_REISSUED);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_DEACTIVATED);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_REACTIVATED);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.PLATFORM_ADMIN,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_UPDATED);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.PLATFORM_ADMIN,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_INVITE_REISSUED);
        order.verify(auditService, times(2))
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.PLATFORM_ADMIN,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_DEACTIVATED);
        order.verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.PLATFORM_ADMIN,
                        academyId,
                        membershipId,
                        AdministrativeAction.PROFESSIONAL_REACTIVATED);
        order.verifyNoMoreInteractions();
    }
}

package com.fitmanager.identity;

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
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestão cadastral básica, reemissão de convite e controle de desativação/reativação para
 * profissionais vinculados a uma academia.
 */
@Service
@Transactional
public class ProfessionalManagementService {

    private final AcademyRepository academyRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final AccessProvisioningService accessProvisioningService;
    private final AdministrativeAuditService auditService;
    private final AcademyPlanLimitService planLimitService;
    private final Clock clock;

    public ProfessionalManagementService(
            AcademyRepository academyRepository,
            UserAcademyMembershipRepository membershipRepository,
            AccessProvisioningService accessProvisioningService,
            AdministrativeAuditService auditService,
            AcademyPlanLimitService planLimitService,
            Clock clock) {
        this.academyRepository = academyRepository;
        this.membershipRepository = membershipRepository;
        this.accessProvisioningService = accessProvisioningService;
        this.auditService = auditService;
        this.planLimitService = planLimitService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ProfessionalResponse> listInAcademy(AcademyScope scope, Boolean activeFilter) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        return listForAcademy(scope.academyId(), activeFilter);
    }

    @Transactional(readOnly = true)
    public List<ProfessionalResponse> listByPlatformAdmin(
            boolean platformAdmin, UUID academyId, Boolean activeFilter) {
        requirePlatformAdmin(platformAdmin);
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        return listForAcademy(academyId, activeFilter);
    }

    @Transactional(readOnly = true)
    public ProfessionalResponse getByIdInAcademy(AcademyScope scope, UUID membershipId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return getByIdForAcademy(scope.academyId(), membershipId);
    }

    @Transactional(readOnly = true)
    public ProfessionalResponse getByIdByPlatformAdmin(
            boolean platformAdmin, UUID academyId, UUID membershipId) {
        requirePlatformAdmin(platformAdmin);
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return getByIdForAcademy(academyId, membershipId);
    }

    public ProfessionalResponse updateInAcademy(
            AcademyScope scope,
            UUID actorUserId,
            UUID membershipId,
            UpdateProfessionalCommand command) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        AuditContext audit = AuditContext.academyScope(actorUserId, scope.academyId());
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        return updateProfessional(audit, membershipId, command, false);
    }

    public ProfessionalResponse updateByPlatformAdmin(
            boolean platformAdmin,
            UUID actorUserId,
            UUID academyId,
            UUID membershipId,
            UpdateProfessionalCommand command) {
        requirePlatformAdmin(platformAdmin);
        AuditContext audit = AuditContext.platformAdmin(actorUserId, academyId);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        return updateProfessional(audit, membershipId, command, true);
    }

    public ReissueProfessionalInviteResponse reissueInviteInAcademy(
            AcademyScope scope, UUID actorUserId, UUID membershipId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        AuditContext audit = AuditContext.academyScope(actorUserId, scope.academyId());
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return reissueInviteForAcademy(audit, membershipId);
    }

    public ReissueProfessionalInviteResponse reissueInviteByPlatformAdmin(
            boolean platformAdmin, UUID actorUserId, UUID academyId, UUID membershipId) {
        requirePlatformAdmin(platformAdmin);
        AuditContext audit = AuditContext.platformAdmin(actorUserId, academyId);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return reissueInviteForAcademy(audit, membershipId);
    }

    public ProfessionalResponse deactivateInAcademy(
            AcademyScope scope, UUID actorUserId, UUID membershipId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        AuditContext audit = AuditContext.academyScope(actorUserId, scope.academyId());
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return deactivateProfessional(audit, membershipId, true);
    }

    public ProfessionalResponse deactivateByPlatformAdmin(
            boolean platformAdmin, UUID actorUserId, UUID academyId, UUID membershipId) {
        requirePlatformAdmin(platformAdmin);
        AuditContext audit = AuditContext.platformAdmin(actorUserId, academyId);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return deactivateProfessional(audit, membershipId, false);
    }

    public ProfessionalResponse reactivateInAcademy(
            AcademyScope scope, UUID actorUserId, UUID membershipId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        AuditContext audit = AuditContext.academyScope(actorUserId, scope.academyId());
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return reactivateProfessional(audit, membershipId);
    }

    public ProfessionalResponse reactivateByPlatformAdmin(
            boolean platformAdmin, UUID actorUserId, UUID academyId, UUID membershipId) {
        requirePlatformAdmin(platformAdmin);
        AuditContext audit = AuditContext.platformAdmin(actorUserId, academyId);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return reactivateProfessional(audit, membershipId);
    }

    private List<ProfessionalResponse> listForAcademy(UUID academyId, Boolean activeFilter) {
        requireExistingAcademy(academyId);
        List<UserAcademyMembership> memberships =
                activeFilter == null
                        ? membershipRepository
                                .findAllWithUserAndAcademyByAcademyIdAndRoleOrderByName(
                                        academyId, MembershipRole.PROFESSIONAL)
                        : membershipRepository
                                .findAllWithUserAndAcademyByAcademyIdAndRoleAndActiveOrderByName(
                                        academyId, MembershipRole.PROFESSIONAL, activeFilter);
        return memberships.stream().map(ProfessionalResponse::from).toList();
    }

    private ProfessionalResponse getByIdForAcademy(UUID academyId, UUID membershipId) {
        requireExistingAcademy(academyId);
        UserAcademyMembership membership = requireProfessionalMembership(academyId, membershipId);
        return ProfessionalResponse.from(membership);
    }

    private ProfessionalResponse updateProfessional(
            AuditContext audit,
            UUID membershipId,
            UpdateProfessionalCommand command,
            boolean allowMultiAcademyRename) {
        UUID academyId = audit.academyId();
        UserAcademyMembership membership =
                requireActiveAcademyAndProfessionalMembership(academyId, membershipId);
        if (!membership.isActive()) {
            throw new BusinessRuleException("Vínculo profissional inativo não pode ser editado.");
        }
        User user = membership.getUser();
        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException("Conta desativada não pode ser editada.");
        }
        if (!allowMultiAcademyRename
                && membershipRepository.existsByUserIdAndAcademyIdNot(user.getId(), academyId)) {
            throw new BusinessRuleException(
                    "Não é permitido alterar os dados de usuário vinculado a outra academia.");
        }

        Instant now = Instant.now(clock);
        user.rename(command.name(), now);
        membership.markUpdated(now);
        record(audit, membership, AdministrativeAction.PROFESSIONAL_UPDATED);
        return ProfessionalResponse.from(membership);
    }

    private ReissueProfessionalInviteResponse reissueInviteForAcademy(
            AuditContext audit, UUID membershipId) {
        requireExistingAcademy(audit.academyId());
        UserAcademyMembership membership =
                requireProfessionalMembership(audit.academyId(), membershipId);
        ReissueActivationResult result =
                accessProvisioningService.reissueActivationInviteForPendingMembership(membership);
        record(audit, membership, AdministrativeAction.PROFESSIONAL_INVITE_REISSUED);
        return new ReissueProfessionalInviteResponse(
                membership.getId(),
                result.userId(),
                result.academyId(),
                membership.getUser().getStatus(),
                result.activationToken(),
                result.expiresAt());
    }

    private ProfessionalResponse deactivateProfessional(
            AuditContext audit, UUID membershipId, boolean forbidSelfDeactivation) {
        UserAcademyMembership membership =
                requireActiveAcademyAndProfessionalMembership(audit.academyId(), membershipId);
        if (forbidSelfDeactivation
                && audit.actorUserId().equals(membership.getUser().getId())) {
            throw new BusinessRuleException(
                    "Não é permitido desativar o próprio vínculo profissional pelo escopo da"
                            + " academia.");
        }
        membership.deactivate(Instant.now(clock));
        record(audit, membership, AdministrativeAction.PROFESSIONAL_DEACTIVATED);
        return ProfessionalResponse.from(membership);
    }

    private ProfessionalResponse reactivateProfessional(AuditContext audit, UUID membershipId) {
        UserAcademyMembership membership =
                requireActiveAcademyAndProfessionalMembership(audit.academyId(), membershipId);
        if (membership.getUser().getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException(
                    "Conta desativada não pode ter vínculo profissional reativado.");
        }
        if (!membership.isActive()) {
            planLimitService.checkCanActivateMember(
                    audit.academyId(),
                    MembershipRole.PROFESSIONAL,
                    () ->
                            membershipRepository.countByAcademyIdAndRoleAndActiveTrue(
                                    audit.academyId(), MembershipRole.PROFESSIONAL));
        }
        membership.reactivate(Instant.now(clock));
        record(audit, membership, AdministrativeAction.PROFESSIONAL_REACTIVATED);
        return ProfessionalResponse.from(membership);
    }

    private void record(
            AuditContext audit, UserAcademyMembership membership, AdministrativeAction action) {
        auditService.recordMembershipAction(
                audit.actorUserId(), audit.origin(), audit.academyId(), membership.getId(), action);
    }

    private UserAcademyMembership requireActiveAcademyAndProfessionalMembership(
            UUID academyId, UUID membershipId) {
        Academy academy = requireExistingAcademy(academyId);
        UserAcademyMembership membership = requireProfessionalMembership(academyId, membershipId);
        if (!academy.isActive()) {
            throw new BusinessRuleException("Academia inativa não permite alterar profissionais.");
        }
        return membership;
    }

    private static void requireProfessionalRole(AcademyScope scope) {
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem gerenciar profissionais.");
        }
    }

    private Academy requireExistingAcademy(UUID academyId) {
        return academyRepository
                .findById(academyId)
                .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
    }

    private UserAcademyMembership requireProfessionalMembership(UUID academyId, UUID membershipId) {
        return membershipRepository
                .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipId, academyId, MembershipRole.PROFESSIONAL)
                .orElseThrow(() -> new ResourceNotFoundException("Profissional não encontrado."));
    }

    private static void requirePlatformAdmin(boolean platformAdmin) {
        if (!platformAdmin) {
            throw new ForbiddenException(
                    "Apenas administrador da plataforma pode gerenciar profissionais por este"
                            + " acesso.");
        }
    }

    /** Ator, origem e academia de uma operação mutável, validados antes de tocar repositórios. */
    private record AuditContext(UUID actorUserId, AuditOrigin origin, UUID academyId) {

        AuditContext {
            Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
            Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        }

        static AuditContext academyScope(UUID actorUserId, UUID academyId) {
            return new AuditContext(actorUserId, AuditOrigin.ACADEMY_SCOPE, academyId);
        }

        static AuditContext platformAdmin(UUID actorUserId, UUID academyId) {
            return new AuditContext(actorUserId, AuditOrigin.PLATFORM_ADMIN, academyId);
        }
    }
}

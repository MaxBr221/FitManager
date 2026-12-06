package com.fitmanager.identity;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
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

/** Gestão cadastral básica e reemissão de convite para profissionais vinculados a uma academia. */
@Service
@Transactional
public class ProfessionalManagementService {

    private final AcademyRepository academyRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final AccessProvisioningService accessProvisioningService;
    private final Clock clock;

    public ProfessionalManagementService(
            AcademyRepository academyRepository,
            UserAcademyMembershipRepository membershipRepository,
            AccessProvisioningService accessProvisioningService,
            Clock clock) {
        this.academyRepository = academyRepository;
        this.membershipRepository = membershipRepository;
        this.accessProvisioningService = accessProvisioningService;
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
            AcademyScope scope, UUID membershipId, UpdateProfessionalCommand command) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        return updateProfessional(scope.academyId(), membershipId, command, false);
    }

    public ProfessionalResponse updateByPlatformAdmin(
            boolean platformAdmin,
            UUID academyId,
            UUID membershipId,
            UpdateProfessionalCommand command) {
        requirePlatformAdmin(platformAdmin);
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        return updateProfessional(academyId, membershipId, command, true);
    }

    public ReissueProfessionalInviteResponse reissueInviteInAcademy(
            AcademyScope scope, UUID membershipId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return reissueInviteForAcademy(scope.academyId(), membershipId);
    }

    public ReissueProfessionalInviteResponse reissueInviteByPlatformAdmin(
            boolean platformAdmin, UUID academyId, UUID membershipId) {
        requirePlatformAdmin(platformAdmin);
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        return reissueInviteForAcademy(academyId, membershipId);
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
            UUID academyId,
            UUID membershipId,
            UpdateProfessionalCommand command,
            boolean allowMultiAcademyRename) {
        Academy academy = requireExistingAcademy(academyId);
        UserAcademyMembership membership = requireProfessionalMembership(academyId, membershipId);
        if (!academy.isActive()) {
            throw new BusinessRuleException("Academia inativa não permite alterar profissionais.");
        }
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
        return ProfessionalResponse.from(membership);
    }

    private ReissueProfessionalInviteResponse reissueInviteForAcademy(
            UUID academyId, UUID membershipId) {
        requireExistingAcademy(academyId);
        UserAcademyMembership membership = requireProfessionalMembership(academyId, membershipId);
        ReissueActivationResult result =
                accessProvisioningService.reissueActivationInviteForPendingMembership(membership);
        return new ReissueProfessionalInviteResponse(
                membership.getId(),
                result.userId(),
                result.academyId(),
                membership.getUser().getStatus(),
                result.activationToken(),
                result.expiresAt());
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
}

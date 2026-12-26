package com.fitmanager.identity;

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
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provisiona acessos e emite ou renova convites de ativação sob escopo validado de academia ou
 * governança global da plataforma.
 */
@Service
@Transactional
public class AccessProvisioningService {

    private final UserRepository userRepository;
    private final AcademyRepository academyRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final ActivationTokenRepository activationTokenRepository;
    private final AuthProperties authProperties;
    private final AdministrativeAuditService auditService;
    private final AcademyPlanLimitService planLimitService;
    private final Clock clock;

    public AccessProvisioningService(
            UserRepository userRepository,
            AcademyRepository academyRepository,
            UserAcademyMembershipRepository membershipRepository,
            ActivationTokenRepository activationTokenRepository,
            AuthProperties authProperties,
            AdministrativeAuditService auditService,
            AcademyPlanLimitService planLimitService,
            Clock clock) {
        this.userRepository = userRepository;
        this.academyRepository = academyRepository;
        this.membershipRepository = membershipRepository;
        this.activationTokenRepository = activationTokenRepository;
        this.authProperties = authProperties;
        this.auditService = auditService;
        this.planLimitService = planLimitService;
        this.clock = clock;
    }

    public ProvisionAccessResult provisionInAcademy(
            AcademyScope scope, UUID actorUserId, ProvisionAcademyAccessCommand command) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        requireProfessionalRole(scope);
        Academy academy = requireActiveAcademy(scope.academyId());
        ProvisionAccessResult result = provisionForAcademy(academy, command);
        recordLink(actorUserId, AuditOrigin.ACADEMY_SCOPE, result);
        return result;
    }

    public ProvisionAccessResult provisionByPlatformAdmin(
            boolean platformAdmin,
            UUID actorUserId,
            UUID academyId,
            ProvisionAcademyAccessCommand command) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        if (!platformAdmin) {
            throw new ForbiddenException(
                    "Apenas administrador da plataforma pode provisionar acesso inicial.");
        }
        Academy academy = requireActiveAcademy(academyId);
        ProvisionAccessResult result = provisionForAcademy(academy, command);
        recordLink(actorUserId, AuditOrigin.PLATFORM_ADMIN, result);
        return result;
    }

    public ReissueActivationResult reissueActivationInvite(AcademyScope scope, String rawEmail) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireProfessionalRole(scope);
        Academy academy = requireActiveAcademy(scope.academyId());

        String normalizedEmail = User.normalizeEmail(rawEmail);
        User user =
                userRepository
                        .findByEmailIgnoreCase(normalizedEmail)
                        .filter(
                                found ->
                                        membershipRepository
                                                .existsByUserIdAndAcademyIdAndActiveTrue(
                                                        found.getId(), academy.getId()))
                        .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        return reissueForPendingUser(user, academy.getId());
    }

    public ReissueActivationResult reissueActivationInviteForPendingMembership(
            UserAcademyMembership membership) {
        Objects.requireNonNull(membership, "membership não pode ser nulo.");
        if (!membership.getAcademy().isActive()) {
            throw new BusinessRuleException("Academia inativa não pode reemitir convites.");
        }
        if (!membership.isActive()) {
            throw new BusinessRuleException("Vínculo inativo não pode receber reemissão de convite.");
        }
        return reissueForPendingUser(membership.getUser(), membership.getAcademy().getId());
    }

    private ReissueActivationResult reissueForPendingUser(User user, UUID academyId) {
        if (user.getStatus() != UserStatus.PENDING_ACTIVATION) {
            throw new BusinessRuleException(
                    "Convite só pode ser reemitido para conta pendente de ativação.");
        }

        IssuedToken issued = issueFreshActivationToken(user, Instant.now(clock));
        return new ReissueActivationResult(
                user.getId(), academyId, issued.rawToken(), issued.expiresAt());
    }

    private ProvisionAccessResult provisionForAcademy(
            Academy academy, ProvisionAcademyAccessCommand command) {
        Instant now = Instant.now(clock);
        User user = findOrCreatePendingUser(command, now);
        UserAcademyMembership membership =
                ensureActiveMembership(user, academy, command.role(), now);

        if (user.getStatus() == UserStatus.ACTIVE) {
            return new ProvisionAccessResult(
                    membership.getId(),
                    user.getId(),
                    academy.getId(),
                    command.role(),
                    UserStatus.ACTIVE,
                    false,
                    null,
                    null);
        }

        IssuedToken issued = issueFreshActivationToken(user, now);
        return new ProvisionAccessResult(
                membership.getId(),
                user.getId(),
                academy.getId(),
                command.role(),
                UserStatus.PENDING_ACTIVATION,
                true,
                issued.rawToken(),
                issued.expiresAt());
    }

    private User findOrCreatePendingUser(ProvisionAcademyAccessCommand command, Instant now) {
        Optional<User> existing = userRepository.findByEmailIgnoreCase(command.email());
        if (existing.isEmpty()) {
            return userRepository.save(
                    User.createPendingActivation(command.name(), command.email(), false, now));
        }
        User user = existing.get();
        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException("Conta desativada não pode receber novos acessos.");
        }
        return user;
    }

    private UserAcademyMembership ensureActiveMembership(
            User user, Academy academy, MembershipRole role, Instant now) {
        Optional<UserAcademyMembership> existing =
                membershipRepository.findByUserIdAndAcademyIdAndRole(
                        user.getId(), academy.getId(), role);
        if (existing.isEmpty()) {
            planLimitService.checkCanActivateMember(
                    academy.getId(),
                    role,
                    () ->
                            membershipRepository.countByAcademyIdAndRoleAndActiveTrue(
                                    academy.getId(), role));
            return membershipRepository.save(UserAcademyMembership.grant(user, academy, role, now));
        }
        UserAcademyMembership membership = existing.get();
        if (membership.isActive()) {
            throw new ConflictException("Vínculo ativo já existe para este usuário na academia.");
        }
        planLimitService.checkCanActivateMember(
                academy.getId(),
                role,
                () ->
                        membershipRepository.countByAcademyIdAndRoleAndActiveTrue(
                                academy.getId(), role));
        membership.reactivate(now);
        return membership;
    }

    private IssuedToken issueFreshActivationToken(User user, Instant now) {
        activationTokenRepository.revokeOpenTokensByUserId(user.getId(), now);

        String rawToken = ActivationTokenCrypto.generateRawToken();
        String tokenHash = ActivationTokenCrypto.sha256Hex(rawToken);
        Instant expiresAt = now.plus(authProperties.activationTokenTtl());

        activationTokenRepository.save(ActivationToken.issue(user, tokenHash, expiresAt, now));
        return new IssuedToken(rawToken, expiresAt);
    }

    private void recordLink(UUID actorUserId, AuditOrigin origin, ProvisionAccessResult result) {
        AdministrativeAction action =
                result.role() == MembershipRole.PROFESSIONAL
                        ? AdministrativeAction.PROFESSIONAL_LINKED
                        : AdministrativeAction.STUDENT_LINKED;
        auditService.recordMembershipAction(
                actorUserId, origin, result.academyId(), result.membershipId(), action);
    }

    private void requireProfessionalRole(AcademyScope scope) {
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais da academia podem provisionar acessos.");
        }
    }

    private Academy requireActiveAcademy(UUID academyId) {
        Academy academy =
                academyRepository
                        .findById(academyId)
                        .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
        if (!academy.isActive()) {
            throw new BusinessRuleException("Academia inativa não pode receber novos acessos.");
        }
        return academy;
    }

    private record IssuedToken(String rawToken, Instant expiresAt) {

        @Override
        public String toString() {
            return "IssuedToken[expiresAt=" + expiresAt + "]";
        }
    }
}

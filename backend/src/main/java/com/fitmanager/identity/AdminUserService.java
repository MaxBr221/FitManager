package com.fitmanager.identity;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestão administrativa do ciclo de vida global de contas de usuário ({@code ACTIVE} ↔ {@code
 * INACTIVE}) com efeito imediato no login e em JWTs já emitidos (AUT-09, ADR-0002).
 */
@Service
@Transactional
public class AdminUserService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    static final String USER_NOT_FOUND_MESSAGE = "Usuário não encontrado.";

    private final UserRepository userRepository;
    private final AdministrativeAuditService auditService;
    private final Clock clock;

    public AdminUserService(
            UserRepository userRepository,
            AdministrativeAuditService auditService,
            Clock clock) {
        this.userRepository =
                Objects.requireNonNull(userRepository, "userRepository não pode ser nulo.");
        this.auditService = Objects.requireNonNull(auditService, "auditService não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    @Transactional(readOnly = true)
    public AdminUserPageResponse list(boolean platformAdmin, UserStatus status, int page, int size) {
        requirePlatformAdmin(platformAdmin);
        if (page < 0) {
            throw new BadRequestException("Página deve ser maior ou igual a 0.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new BadRequestException(
                    "Tamanho da página deve estar entre 1 e " + MAX_SIZE + ".");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Deslocamento da paginação excede o limite suportado.");
        }
        Pageable pageable = PageRequest.of(page, size);
        Page<User> result =
                status == null
                        ? userRepository.findAllOrdered(pageable)
                        : userRepository.findAllByStatusOrdered(status, pageable);
        return AdminUserPageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getById(boolean platformAdmin, UUID userId) {
        requirePlatformAdmin(platformAdmin);
        return AdminUserResponse.from(findUser(userId));
    }

    public AdminUserResponse deactivate(boolean platformAdmin, UUID actorUserId, UUID targetUserId) {
        requirePlatformAdmin(platformAdmin);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(targetUserId, "targetUserId não pode ser nulo.");
        if (actorUserId.equals(targetUserId)) {
            throw new BusinessRuleException(
                    "Administrador da plataforma não pode desativar a própria conta.");
        }
        User user = findUserForUpdate(targetUserId);
        if (user.getStatus() == UserStatus.PENDING_ACTIVATION) {
            throw new BusinessRuleException(
                    "Conta pendente de ativação não pode ser desativada antes de concluir o"
                            + " primeiro acesso.");
        }
        if (user.getStatus() == UserStatus.INACTIVE) {
            return AdminUserResponse.from(user);
        }
        user.deactivate(Instant.now(clock));
        User saved = userRepository.saveAndFlush(user);
        auditService.recordUserAccountAction(
                actorUserId, saved.getId(), AdministrativeAction.USER_DEACTIVATED);
        return AdminUserResponse.from(saved);
    }

    public AdminUserResponse reactivate(
            boolean platformAdmin, UUID actorUserId, UUID targetUserId) {
        requirePlatformAdmin(platformAdmin);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(targetUserId, "targetUserId não pode ser nulo.");
        User user = findUserForUpdate(targetUserId);
        if (user.getStatus() == UserStatus.ACTIVE) {
            return AdminUserResponse.from(user);
        }
        user.reactivate(Instant.now(clock));
        User saved = userRepository.saveAndFlush(user);
        auditService.recordUserAccountAction(
                actorUserId, saved.getId(), AdministrativeAction.USER_REACTIVATED);
        return AdminUserResponse.from(saved);
    }

    private User findUser(UUID userId) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        return userRepository
                .findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MESSAGE));
    }

    private User findUserForUpdate(UUID userId) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        return userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MESSAGE));
    }

    private static void requirePlatformAdmin(boolean platformAdmin) {
        if (!platformAdmin) {
            throw new ForbiddenException("Acesso restrito a administrador da plataforma.");
        }
    }
}

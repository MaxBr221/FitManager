package com.fitmanager.notification;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso da caixa de entrada interna de notificações do membro autenticado na academia
 * (NOT-02, ADR-0001).
 */
@Service
@Transactional
public class NotificationInboxService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    static final String NOTIFICATION_NOT_FOUND_MESSAGE = "Notificação não encontrada.";

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationInboxService(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository =
                Objects.requireNonNull(
                        notificationRepository, "notificationRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse list(
            AcademyScope scope, UUID actorUserId, boolean unreadOnly, Integer page, Integer size) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");

        int safePage = page != null ? page : DEFAULT_PAGE;
        int safeSize = size != null ? size : DEFAULT_SIZE;
        if (safePage < 0) {
            throw new BadRequestException("O parâmetro 'page' deve ser maior ou igual a 0.");
        }
        if (safeSize < 1 || safeSize > MAX_SIZE) {
            throw new BadRequestException(
                    "O parâmetro 'size' deve estar entre 1 e " + MAX_SIZE + ".");
        }
        if ((long) safePage * safeSize > Integer.MAX_VALUE) {
            throw new BadRequestException("A paginação solicitada excede o limite permitido.");
        }

        PageRequest pageable = PageRequest.of(safePage, safeSize);
        Page<Notification> result =
                unreadOnly
                        ? notificationRepository
                                .findByAcademyIdAndRecipientUserIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(
                                        scope.academyId(), actorUserId, pageable)
                        : notificationRepository
                                .findByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                        scope.academyId(), actorUserId, pageable);

        return NotificationPageResponse.from(result.map(NotificationResponse::from));
    }

    @Transactional(readOnly = true)
    public UnreadNotificationsCountResponse countUnread(AcademyScope scope, UUID actorUserId) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        long unread =
                notificationRepository.countByAcademyIdAndRecipientUserIdAndReadAtIsNull(
                        scope.academyId(), actorUserId);
        return new UnreadNotificationsCountResponse(unread);
    }

    public NotificationResponse markAsRead(
            AcademyScope scope, UUID actorUserId, UUID notificationId) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(notificationId, "notificationId não pode ser nulo.");

        Notification notification =
                notificationRepository
                        .findByIdAndAcademyIdAndRecipientUserId(
                                notificationId, scope.academyId(), actorUserId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                NOTIFICATION_NOT_FOUND_MESSAGE));
        notification.markAsRead(clock.instant().truncatedTo(ChronoUnit.MICROS));
        return NotificationResponse.from(notificationRepository.saveAndFlush(notification));
    }

    public void markAllAsRead(AcademyScope scope, UUID actorUserId) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        notificationRepository.markAllAsRead(
                scope.academyId(), actorUserId, clock.instant().truncatedTo(ChronoUnit.MICROS));
    }

    private static void requireMemberScope(AcademyScope scope) {
        if (scope == null || scope.academyId() == null) {
            throw new ForbiddenException(
                    "Apenas membros ativos da academia podem acessar suas notificações.");
        }
    }
}

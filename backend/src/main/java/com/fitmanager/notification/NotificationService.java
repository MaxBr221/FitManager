package com.fitmanager.notification;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gravação transacional de notificações internas na mesma transação da operação de negócio
 * ({@code Propagation.MANDATORY}), espelhando o padrão de {@code AdministrativeAuditService}
 * (NOT-01).
 */
@Service
public class NotificationService {

    public static final String REFERENCE_TYPE_WORKOUT_PLAN = "WORKOUT_PLAN";
    public static final String REFERENCE_TYPE_REMINDER = "REMINDER";

    private final NotificationRepository notificationRepository;
    private final NotificationEmailOutboxRepository emailOutboxRepository;
    private final NotificationEmailProperties emailProperties;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationEmailOutboxRepository emailOutboxRepository,
            NotificationEmailProperties emailProperties) {
        this.notificationRepository =
                Objects.requireNonNull(
                        notificationRepository, "notificationRepository não pode ser nulo.");
        this.emailOutboxRepository =
                Objects.requireNonNull(
                        emailOutboxRepository, "emailOutboxRepository não pode ser nulo.");
        this.emailProperties =
                Objects.requireNonNull(emailProperties, "emailProperties não pode ser nulo.");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Notification notifyWorkoutPlanReleased(
            UUID academyId,
            UUID recipientUserId,
            UUID workoutPlanId,
            String planTitle,
            Instant now) {
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        String safeTitle = normalizePlanTitle(planTitle);
        Notification notification =
                Notification.create(
                        academyId,
                        recipientUserId,
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        REFERENCE_TYPE_WORKOUT_PLAN,
                        workoutPlanId,
                        "Nova ficha liberada",
                        "A ficha \"" + safeTitle + "\" foi liberada e já está disponível.",
                        now);
        Notification saved = notificationRepository.saveAndFlush(notification);
        enqueueEmailIfEnabled(saved, now);
        return saved;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Notification notifyWorkoutPlanUpdated(
            UUID academyId,
            UUID recipientUserId,
            UUID workoutPlanId,
            String planTitle,
            Instant now) {
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        String safeTitle = normalizePlanTitle(planTitle);
        Notification notification =
                Notification.create(
                        academyId,
                        recipientUserId,
                        NotificationType.WORKOUT_PLAN_UPDATED,
                        REFERENCE_TYPE_WORKOUT_PLAN,
                        workoutPlanId,
                        "Ficha de treino atualizada",
                        "Sua ficha \"" + safeTitle + "\" foi atualizada pelo seu profissional.",
                        now);
        Notification saved = notificationRepository.saveAndFlush(notification);
        enqueueEmailIfEnabled(saved, now);
        return saved;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Notification notifyReminder(
            UUID academyId,
            UUID recipientUserId,
            UUID reminderId,
            String title,
            String message,
            boolean sendEmail,
            Instant now) {
        Objects.requireNonNull(reminderId, "reminderId não pode ser nulo.");
        Notification notification =
                Notification.create(
                        academyId,
                        recipientUserId,
                        NotificationType.REMINDER,
                        REFERENCE_TYPE_REMINDER,
                        reminderId,
                        title,
                        message,
                        now);
        Notification saved = notificationRepository.saveAndFlush(notification);
        if (sendEmail) {
            enqueueEmailIfEnabled(saved, now);
        }
        return saved;
    }

    private void enqueueEmailIfEnabled(Notification notification, Instant now) {
        if (!emailProperties.enabled()) {
            return;
        }
        emailOutboxRepository.saveAndFlush(
                NotificationEmailOutbox.enqueue(
                        notification.getId(),
                        notification.getAcademyId(),
                        notification.getRecipientUserId(),
                        now));
    }

    private static String normalizePlanTitle(String planTitle) {
        if (planTitle == null || planTitle.isBlank()) {
            return "Treino";
        }
        String trimmed = planTitle.trim();
        return trimmed.length() > 120 ? trimmed.substring(0, 120) : trimmed;
    }
}

package com.fitmanager.notification;

import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Agendador periódico para drenagem da outbox de notificações por e-mail. Instanciado somente
 * quando {@code fitmanager.notifications.email.enabled=true} (NOT-03).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "fitmanager.notifications.email",
        name = "enabled",
        havingValue = "true")
public class NotificationEmailScheduler {

    private final NotificationEmailDispatcher dispatcher;

    public NotificationEmailScheduler(NotificationEmailDispatcher dispatcher) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher não pode ser nulo.");
    }

    @Scheduled(fixedDelayString = "${fitmanager.notifications.email.poll-interval-ms:30000}")
    public void run() {
        dispatcher.dispatchDueEmails();
    }
}

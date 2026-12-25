package com.fitmanager.notification;

import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Agendador periódico de lembretes configuráveis. Instanciado somente quando {@code
 * fitmanager.reminders.enabled=true} (NOT-04).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "fitmanager.reminders",
        name = "enabled",
        havingValue = "true")
public class ReminderScheduler {

    private final ReminderDispatcher dispatcher;

    public ReminderScheduler(ReminderDispatcher dispatcher) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher não pode ser nulo.");
    }

    @Scheduled(fixedDelayString = "${fitmanager.reminders.poll-interval-ms:60000}")
    public void run() {
        dispatcher.dispatchDueReminders();
    }
}

package com.fitmanager.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração *fail-closed* do agendador de lembretes configuráveis (NOT-04). Permanece desligado
 * por padrão ({@code enabled=false}) para manter ambientes locais/testes determinísticos.
 */
@ConfigurationProperties(prefix = "fitmanager.reminders")
public record ReminderProperties(boolean enabled, Integer batchSize, Long pollIntervalMs) {

    public static final int DEFAULT_BATCH_SIZE = 20;
    public static final int MAX_BATCH_SIZE = 100;
    public static final long DEFAULT_POLL_INTERVAL_MS = 60_000L;
    public static final long MIN_POLL_INTERVAL_MS = 1_000L;

    public ReminderProperties {
        batchSize = batchSize != null ? batchSize : DEFAULT_BATCH_SIZE;
        pollIntervalMs = pollIntervalMs != null ? pollIntervalMs : DEFAULT_POLL_INTERVAL_MS;
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException(
                    "fitmanager.reminders.batch-size deve estar entre 1 e "
                            + MAX_BATCH_SIZE
                            + ".");
        }
        if (pollIntervalMs < MIN_POLL_INTERVAL_MS) {
            throw new IllegalArgumentException(
                    "fitmanager.reminders.poll-interval-ms deve ser >= "
                            + MIN_POLL_INTERVAL_MS
                            + ".");
        }
    }

    public static ReminderProperties disabled() {
        return new ReminderProperties(false, null, null);
    }
}

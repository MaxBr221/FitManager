package com.fitmanager.notification;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração *fail-closed* do envio de notificações por e-mail (NOT-03).
 *
 * <p>Permanece desabilitada por padrão ({@code enabled=false}) para não exigir servidor SMTP em
 * ambientes locais/testes e evitar acúmulo indefinido na tabela {@code notification_email_outbox}.
 */
@ConfigurationProperties(prefix = "fitmanager.notifications.email")
public record NotificationEmailProperties(
        boolean enabled,
        String fromAddress,
        String fromName,
        String publicAppUrl,
        Integer batchSize,
        Integer maxAttempts,
        Duration initialBackoff,
        Duration maxBackoff,
        Long pollIntervalMs,
        Duration processingTimeout) {

    public static final String DEFAULT_FROM_NAME = "FitManager";
    public static final int DEFAULT_BATCH_SIZE = 20;
    public static final int MAX_BATCH_SIZE = 100;
    public static final int DEFAULT_MAX_ATTEMPTS = 5;
    public static final int MAX_ALLOWED_ATTEMPTS = 10;
    public static final Duration DEFAULT_INITIAL_BACKOFF = Duration.ofMinutes(1);
    public static final Duration DEFAULT_MAX_BACKOFF = Duration.ofHours(1);
    public static final long DEFAULT_POLL_INTERVAL_MS = 30_000L;
    public static final long MIN_POLL_INTERVAL_MS = 1_000L;
    public static final Duration DEFAULT_PROCESSING_TIMEOUT = Duration.ofMinutes(5);

    private static final Pattern SIMPLE_EMAIL_PATTERN =
            Pattern.compile("^[^\\s@<>,;:\"\\\\()\\[\\]\\r\\n]+@[^\\s@<>,;:\"\\\\()\\[\\]\\r\\n]+\\.[^\\s@<>,;:\"\\\\()\\[\\]\\r\\n]+$");

    public NotificationEmailProperties {
        fromAddress = fromAddress == null || fromAddress.isBlank() ? null : fromAddress.strip();
        fromName =
                fromName == null || fromName.isBlank() ? DEFAULT_FROM_NAME : fromName.strip();
        publicAppUrl = normalizeOptionalBaseUrl(publicAppUrl);
        batchSize = batchSize != null ? batchSize : DEFAULT_BATCH_SIZE;
        maxAttempts = maxAttempts != null ? maxAttempts : DEFAULT_MAX_ATTEMPTS;
        initialBackoff = initialBackoff != null ? initialBackoff : DEFAULT_INITIAL_BACKOFF;
        maxBackoff = maxBackoff != null ? maxBackoff : DEFAULT_MAX_BACKOFF;
        pollIntervalMs = pollIntervalMs != null ? pollIntervalMs : DEFAULT_POLL_INTERVAL_MS;
        processingTimeout =
                processingTimeout != null ? processingTimeout : DEFAULT_PROCESSING_TIMEOUT;

        if (containsControlChars(fromName)) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.from-name não pode conter caracteres de"
                            + " controle.");
        }
        if (enabled) {
            if (fromAddress == null || !isValidEmailAddress(fromAddress)) {
                throw new IllegalArgumentException(
                        "fitmanager.notifications.email.from-address válido é obrigatório quando"
                                + " enabled=true.");
            }
        } else if (fromAddress != null && !isValidEmailAddress(fromAddress)) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.from-address possui formato inválido.");
        }
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.batch-size deve estar entre 1 e "
                            + MAX_BATCH_SIZE
                            + ".");
        }
        if (maxAttempts < 1 || maxAttempts > MAX_ALLOWED_ATTEMPTS) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.max-attempts deve estar entre 1 e "
                            + MAX_ALLOWED_ATTEMPTS
                            + ".");
        }
        if (initialBackoff.isZero() || initialBackoff.isNegative()) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.initial-backoff deve ser positivo.");
        }
        if (maxBackoff.compareTo(initialBackoff) < 0) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.max-backoff deve ser maior ou igual a"
                            + " initial-backoff.");
        }
        if (pollIntervalMs < MIN_POLL_INTERVAL_MS) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.poll-interval-ms deve ser >= "
                            + MIN_POLL_INTERVAL_MS
                            + ".");
        }
        if (processingTimeout.isZero() || processingTimeout.isNegative()) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.processing-timeout deve ser positivo.");
        }
    }

    public static NotificationEmailProperties disabled() {
        return new NotificationEmailProperties(
                false, null, DEFAULT_FROM_NAME, null, null, null, null, null, null, null);
    }

    static boolean isValidEmailAddress(String email) {
        return email != null
                && email.length() <= 254
                && !containsControlChars(email)
                && SIMPLE_EMAIL_PATTERN.matcher(email).matches();
    }

    private static boolean containsControlChars(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeOptionalBaseUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String candidate = rawUrl.strip();
        while (candidate.endsWith("/")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        if (containsControlChars(candidate)) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url não pode conter caracteres de"
                            + " controle.");
        }
        if (candidate.endsWith(":")) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url possui porta vazia.");
        }
        URI uri;
        try {
            uri = new URI(candidate);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url possui URI inválida.", ex);
        }
        String scheme = uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url deve usar http ou https.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url deve informar um host válido.");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url não pode conter credenciais.");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url não pode conter query ou"
                            + " fragment.");
        }
        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw new IllegalArgumentException(
                    "fitmanager.notifications.email.public-app-url possui porta fora da faixa"
                            + " 1..65535.");
        }
        return candidate;
    }

    @Override
    public String toString() {
        return "NotificationEmailProperties[enabled="
                + enabled
                + ", batchSize="
                + batchSize
                + ", maxAttempts="
                + maxAttempts
                + ", pollIntervalMs="
                + pollIntervalMs
                + "]";
    }
}

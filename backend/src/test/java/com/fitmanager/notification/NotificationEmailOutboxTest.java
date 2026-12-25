package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class NotificationEmailOutboxTest {

    private static final Instant T0 = Instant.parse("2026-12-24T15:00:00Z");

    @Test
    void transitionsThroughProcessingRetryBackoffFailedSentSkippedAndMasksToString() {
        NotificationEmailOutbox outbox =
                NotificationEmailOutbox.enqueue(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        assertThat(outbox.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PENDING);
        assertThat(outbox.toString())
                .doesNotContain("recipientUserId")
                .doesNotContain(outbox.getRecipientUserId().toString());

        // Transições finais diretas a partir de PENDING devem falhar
        assertThatThrownBy(() -> outbox.markSent(T0.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> outbox.markSkipped("USER_INACTIVE", T0.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class);

        // Tentativa 1 falha -> volta para PENDING com backoff 1m
        outbox.markProcessing(T0.plusSeconds(1));
        assertThat(outbox.getAttemptCount()).isEqualTo(1);
        assertThat(outbox.matchesLease(1, T0.plusSeconds(1))).isTrue();
        assertThat(outbox.matchesLease(2, T0.plusSeconds(1))).isFalse();

        // Renovação de lease antes do I/O SMTP
        outbox.renewLease(T0.plusSeconds(2));
        assertThat(outbox.matchesLease(1, T0.plusSeconds(2))).isTrue();
        assertThat(outbox.matchesLease(1, T0.plusSeconds(1))).isFalse();

        outbox.markRetryOrFailed(
                "SMTP_SEND_FAILED",
                3,
                Duration.ofMinutes(1),
                Duration.ofMinutes(5),
                T0.plusSeconds(3));
        assertThat(outbox.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PENDING);
        assertThat(outbox.getNextAttemptAt())
                .isEqualTo(T0.plusSeconds(3).plus(Duration.ofMinutes(1)));
        assertThat(outbox.getLastErrorCode()).isEqualTo("SMTP_SEND_FAILED");
        assertThat(outbox.getLockedAt()).isNull();

        // Tentativa 2 falha com código inválido contendo CRLF/PII -> sanitizeCode usa fallback
        outbox.markProcessing(T0.plusSeconds(70));
        outbox.markRetryOrFailed(
                "bad\r\ncode user@x.com",
                3,
                Duration.ofMinutes(1),
                Duration.ofMinutes(5),
                T0.plusSeconds(71));
        assertThat(outbox.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PENDING);
        assertThat(outbox.getLastErrorCode()).isEqualTo("SMTP_SEND_FAILED");
        assertThat(outbox.getNextAttemptAt())
                .isEqualTo(T0.plusSeconds(71).plus(Duration.ofMinutes(2)));

        // Tentativa 3 falha -> esgota maxAttempts -> FAILED (estado terminal)
        outbox.markProcessing(T0.plusSeconds(200));
        outbox.markRetryOrFailed(
                "SMTP_AUTH_FAILED",
                3,
                Duration.ofMinutes(1),
                Duration.ofMinutes(5),
                T0.plusSeconds(201));
        assertThat(outbox.getStatus()).isEqualTo(NotificationEmailOutboxStatus.FAILED);
        assertThat(outbox.getLastErrorCode()).isEqualTo("SMTP_AUTH_FAILED");
        assertThat(outbox.getLockedAt()).isNull();
        assertThatThrownBy(() -> outbox.markProcessing(T0.plusSeconds(210)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> outbox.markSent(T0.plusSeconds(210)))
                .isInstanceOf(IllegalStateException.class);

        // Cap de backoff
        assertThat(
                        NotificationEmailOutbox.computeBackoff(
                                20, Duration.ofMinutes(1), Duration.ofMinutes(5)))
                .isEqualTo(Duration.ofMinutes(5));

        // Caminho SKIPPED a partir de PROCESSING com clamp de relógio anterior à criação
        NotificationEmailOutbox skipped =
                NotificationEmailOutbox.enqueue(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        skipped.markProcessing(T0.minusSeconds(10));
        assertThat(skipped.getUpdatedAt()).isEqualTo(T0);
        skipped.markSkipped("USER_INACTIVE", T0.minusSeconds(5));
        assertThat(skipped.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SKIPPED);
        assertThat(skipped.getLastErrorCode()).isEqualTo("USER_INACTIVE");
        assertThat(skipped.getUpdatedAt()).isEqualTo(T0);

        // Caminho SENT a partir de PROCESSING
        NotificationEmailOutbox sent =
                NotificationEmailOutbox.enqueue(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        sent.markProcessing(T0.plusSeconds(5));
        sent.markSent(T0.plusSeconds(6));
        assertThat(sent.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SENT);
        assertThat(sent.getSentAt()).isEqualTo(T0.plusSeconds(6));
        assertThat(sent.getLockedAt()).isNull();
        assertThat(sent.getLastErrorCode()).isNull();

        // Exaustão de PROCESSING travado
        NotificationEmailOutbox exhausted =
                NotificationEmailOutbox.enqueue(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        exhausted.markProcessing(T0.plusSeconds(1));
        exhausted.markExhaustedProcessing("PROCESSING_TIMEOUT_EXHAUSTED", T0.plusSeconds(400));
        assertThat(exhausted.getStatus()).isEqualTo(NotificationEmailOutboxStatus.FAILED);
        assertThat(exhausted.getLastErrorCode()).isEqualTo("PROCESSING_TIMEOUT_EXHAUSTED");
        assertThat(exhausted.getLockedAt()).isNull();
    }
}

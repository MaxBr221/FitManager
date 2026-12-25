package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class NotificationEmailTemplateTest {

    @Test
    void composesPlainTextEmailWithDeepLinkFallbackAndStripsControlChars() {
        Notification planNotification =
                Notification.create(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        "WORKOUT_PLAN",
                        UUID.randomUUID(),
                        "Nova ficha liberada",
                        "A ficha \"Hipertrofia\" foi liberada.",
                        Instant.parse("2026-12-24T15:00:00Z"));

        EmailMessage msg =
                NotificationEmailTemplate.compose(
                        "aluno@academia.com", planNotification, "https://app.fitmanager.local");
        assertThat(msg.recipientEmail()).isEqualTo("aluno@academia.com");
        assertThat(msg.subject()).isEqualTo("[FitManager] Nova ficha liberada");
        assertThat(msg.textBody())
                .contains("Hipertrofia")
                .contains("https://app.fitmanager.local/aluno/ficha");
        assertThat(msg.toString())
                .doesNotContain("aluno@academia.com")
                .doesNotContain("Hipertrofia");

        // Outro referenceType aponta para /aluno/notificacoes
        Notification generalNotification =
                Notification.create(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        NotificationType.WORKOUT_PLAN_UPDATED,
                        "ASSESSMENT",
                        UUID.randomUUID(),
                        "Aviso",
                        "Mensagem.",
                        Instant.parse("2026-12-24T15:00:00Z"));
        EmailMessage generalMsg =
                NotificationEmailTemplate.compose(
                        "aluno@academia.com", generalNotification, "https://app.fitmanager.local");
        assertThat(generalMsg.textBody())
                .contains("https://app.fitmanager.local/aluno/notificacoes");

        // Sem publicAppUrl não inclui link
        EmailMessage withoutUrl =
                NotificationEmailTemplate.compose("aluno@academia.com", planNotification, null);
        assertThat(withoutUrl.textBody()).doesNotContain("Acesse no FitManager");

        // Remove controles ASCII, C1 e separadores Unicode de linha/parágrafo
        assertThat(
                        NotificationEmailTemplate.stripControlChars(
                                "Oi\r\n\u0000\u007F\u0085\u2028\u2029Bcc: evil@x.com"))
                .isEqualTo("OiBcc: evil@x.com");
    }
}

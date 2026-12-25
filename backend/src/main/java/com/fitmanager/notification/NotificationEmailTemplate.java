package com.fitmanager.notification;

import java.util.Objects;

/**
 * Composição determinística de assunto e corpo em texto simples para notificações internas enviadas
 * por e-mail (NOT-03, SEG-03).
 */
final class NotificationEmailTemplate {

    private NotificationEmailTemplate() {}

    static EmailMessage compose(
            String recipientEmail, Notification notification, String publicAppUrl) {
        Objects.requireNonNull(recipientEmail, "recipientEmail não pode ser nulo.");
        Objects.requireNonNull(notification, "notification não pode ser nulo.");

        String cleanTitle = stripControlChars(notification.getTitle());
        String subject = "[FitManager] " + cleanTitle;

        StringBuilder body = new StringBuilder();
        body.append("Olá,").append("\n\n");
        body.append(notification.getMessage()).append("\n");

        if (publicAppUrl != null && !publicAppUrl.isBlank()) {
            String path =
                    "WORKOUT_PLAN".equals(notification.getReferenceType())
                            ? "/aluno/ficha"
                            : "/aluno/notificacoes";
            body.append("\n").append("Acesse no FitManager: ").append(publicAppUrl).append(path);
            body.append("\n");
        }

        body.append("\n").append("Você recebeu este e-mail porque há uma atualização na sua conta.");
        body.append("\n").append("Equipe FitManager");

        return new EmailMessage(recipientEmail, subject, body.toString());
    }

    static String stripControlChars(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!Character.isISOControl(c) && c != '\u2028' && c != '\u2029') {
                out.append(c);
            }
        }
        return out.toString().strip();
    }
}

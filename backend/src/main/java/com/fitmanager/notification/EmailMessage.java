package com.fitmanager.notification;

import java.util.Objects;

/**
 * Mensagem de e-mail em texto simples pronta para envio ({@code SEG-06}: {@code toString()} omite
 * destinatário e conteúdo).
 */
public record EmailMessage(String recipientEmail, String subject, String textBody) {

    public EmailMessage {
        Objects.requireNonNull(recipientEmail, "recipientEmail não pode ser nulo.");
        Objects.requireNonNull(subject, "subject não pode ser nulo.");
        Objects.requireNonNull(textBody, "textBody não pode ser nulo.");
    }

    @Override
    public String toString() {
        return "EmailMessage[subjectLength="
                + subject.length()
                + ", bodyLength="
                + textBody.length()
                + "]";
    }
}

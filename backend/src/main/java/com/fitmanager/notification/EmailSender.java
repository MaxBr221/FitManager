package com.fitmanager.notification;

/** Porta desacoplada para envio de e-mails de notificação (NOT-03). */
public interface EmailSender {

    void send(EmailMessage message);
}

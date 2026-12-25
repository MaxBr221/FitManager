package com.fitmanager.notification;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Adaptador SMTP baseado em {@link JavaMailSender}, ativado somente quando {@code
 * fitmanager.notifications.email.enabled=true} (NOT-03, SEG-03, SEG-06).
 */
@Component
@ConditionalOnProperty(
        prefix = "fitmanager.notifications.email",
        name = "enabled",
        havingValue = "true")
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final NotificationEmailProperties properties;

    public SmtpEmailSender(JavaMailSender mailSender, NotificationEmailProperties properties) {
        this.mailSender = Objects.requireNonNull(mailSender, "mailSender não pode ser nulo.");
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
        if (mailSender instanceof JavaMailSenderImpl impl) {
            if (impl.getHost() == null || impl.getHost().isBlank()) {
                throw new IllegalArgumentException(
                        "spring.mail.host (MAIL_HOST) é obrigatório quando MAIL_ENABLED=true.");
            }
            boolean authEnabled =
                    Boolean.parseBoolean(
                            String.valueOf(impl.getJavaMailProperties().get("mail.smtp.auth")));
            if (authEnabled
                    && (impl.getUsername() == null
                            || impl.getUsername().isBlank()
                            || impl.getPassword() == null
                            || impl.getPassword().isBlank())) {
                throw new IllegalArgumentException(
                        "spring.mail.username e spring.mail.password são obrigatórios quando"
                                + " mail.smtp.auth=true.");
            }
        }
    }

    @Override
    public void send(EmailMessage message) {
        Objects.requireNonNull(message, "message não pode ser nulo.");
        if (!NotificationEmailProperties.isValidEmailAddress(message.recipientEmail())) {
            throw new EmailSendException(
                    "INVALID_EMAIL", "Endereço de destinatário inválido.", null);
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper =
                    new MimeMessageHelper(mimeMessage, false, StandardCharsets.UTF_8.name());
            helper.setFrom(
                    new InternetAddress(
                            properties.fromAddress(),
                            NotificationEmailTemplate.stripControlChars(properties.fromName()),
                            StandardCharsets.UTF_8.name()));
            helper.setTo(message.recipientEmail());
            helper.setSubject(NotificationEmailTemplate.stripControlChars(message.subject()));
            helper.setText(message.textBody(), false);
            mailSender.send(mimeMessage);
        } catch (MailAuthenticationException ex) {
            throw new EmailSendException(
                    "SMTP_AUTH_FAILED", "Falha de autenticação no servidor SMTP.", null);
        } catch (MailPreparationException | MessagingException | UnsupportedEncodingException ex) {
            throw new EmailSendException(
                    "SMTP_MESSAGE_INVALID", "Falha ao montar mensagem de e-mail.", null);
        } catch (MailException ex) {
            throw new EmailSendException("SMTP_SEND_FAILED", "Falha no envio SMTP.", null);
        }
    }
}

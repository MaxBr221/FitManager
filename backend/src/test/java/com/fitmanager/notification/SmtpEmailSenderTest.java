package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@Tag("unit")
class SmtpEmailSenderTest {

    private final NotificationEmailProperties properties =
            new NotificationEmailProperties(
                    true,
                    "no-reply@fitmanager.local",
                    "FitManager",
                    "https://app.fitmanager.local",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null);

    @Test
    void failsClosedWhenJavaMailSenderImplLacksHostOrAuthCredentials() {
        JavaMailSenderImpl noHost = new JavaMailSenderImpl();
        assertThatThrownBy(() -> new SmtpEmailSender(noHost, properties))
                .isInstanceOf(IllegalArgumentException.class);

        JavaMailSenderImpl authMissingCreds = new JavaMailSenderImpl();
        authMissingCreds.setHost("smtp.example.com");
        authMissingCreds.getJavaMailProperties().put("mail.smtp.auth", "true");
        assertThatThrownBy(() -> new SmtpEmailSender(authMissingCreds, properties))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sendsMimeMessageAndSanitizesFailuresWithoutLeakingRawCause() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        SmtpEmailSender sender = new SmtpEmailSender(mailSender, properties);
        sender.send(new EmailMessage("aluno@academia.com", "Assunto\r\nInjetado", "Corpo teste"));

        verify(mailSender).send(mimeMessage);
        assertThat(mimeMessage.getSubject()).isEqualTo("AssuntoInjetado");
        InternetAddress from = (InternetAddress) mimeMessage.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("no-reply@fitmanager.local");
        assertThat(from.getPersonal()).isEqualTo("FitManager");
        assertThat(mimeMessage.getAllRecipients()[0].toString()).isEqualTo("aluno@academia.com");

        assertThatThrownBy(
                        () -> sender.send(new EmailMessage("invalido", "Assunto", "Corpo")))
                .isInstanceOf(EmailSendException.class)
                .hasNoCause()
                .extracting("errorCode")
                .isEqualTo("INVALID_EMAIL");

        doThrow(new MailAuthenticationException("bad creds aluno@academia.com"))
                .when(mailSender)
                .send(any(MimeMessage.class));
        assertThatThrownBy(
                        () ->
                                sender.send(
                                        new EmailMessage("aluno@academia.com", "Assunto", "Corpo")))
                .isInstanceOf(EmailSendException.class)
                .hasNoCause()
                .extracting("errorCode")
                .isEqualTo("SMTP_AUTH_FAILED");

        doThrow(new MailSendException("timeout smtp.secret.internal"))
                .when(mailSender)
                .send(any(MimeMessage.class));
        assertThatThrownBy(
                        () ->
                                sender.send(
                                        new EmailMessage("aluno@academia.com", "Assunto", "Corpo")))
                .isInstanceOf(EmailSendException.class)
                .hasNoCause()
                .extracting("errorCode")
                .isEqualTo("SMTP_SEND_FAILED");
    }
}

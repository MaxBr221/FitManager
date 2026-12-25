package com.fitmanager.notification;

/** Falha sanitizada de envio de e-mail carregando apenas um código seguro ({@code SEG-06}). */
public class EmailSendException extends RuntimeException {

    private final String errorCode;

    public EmailSendException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode == null || errorCode.isBlank() ? "SMTP_SEND_FAILED" : errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}

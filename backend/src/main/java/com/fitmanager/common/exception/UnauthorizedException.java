package com.fitmanager.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends DomainException {

    public UnauthorizedException(String message) {
        this("Não autenticado", message);
    }

    public UnauthorizedException(String title, String message) {
        super(HttpStatus.UNAUTHORIZED, title, message);
    }
}

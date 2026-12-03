package com.fitmanager.common.exception;

import org.springframework.http.HttpStatus;

/** Exceção de domínio para parâmetros ou cabeçalhos HTTP estruturalmente inválidos (HTTP 400). */
public class BadRequestException extends DomainException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, "Requisição inválida", message);
    }
}

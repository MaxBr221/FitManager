package com.fitmanager.identity;

import jakarta.validation.constraints.NotBlank;

/** Credenciais de login; omite dados sensíveis em {@code toString()}. */
public record LoginRequest(
        @NotBlank(message = "E-mail é obrigatório.") String email,
        @NotBlank(message = "Senha é obrigatória.") String password) {

    @Override
    public String toString() {
        return "LoginRequest[email=[REDACTED], password=[REDACTED]]";
    }
}

package com.fitmanager.identity;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Credenciais de login; omite dados sensíveis em {@code toString()}. */
public record LoginRequest(
        @NotBlank(message = "E-mail é obrigatório.")
                @Size(
                        max = DomainText.MAX_EMAIL_LENGTH,
                        message = "E-mail deve ter no máximo 254 caracteres.")
                String email,
        @NotBlank(message = "Senha é obrigatória.")
                @Size(max = 256, message = "Senha excede o tamanho máximo permitido.")
                String password) {

    @Override
    public String toString() {
        return "LoginRequest[email=[REDACTED], password=[REDACTED]]";
    }
}

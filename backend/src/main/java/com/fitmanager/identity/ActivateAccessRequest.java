package com.fitmanager.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload para ativação de conta com token de convite; omite segredos no {@code toString()}. */
public record ActivateAccessRequest(
        @NotBlank(message = "Token de ativação é obrigatório.") String token,
        @NotBlank(message = "Senha é obrigatória.")
                @Size(
                        min = PasswordPolicy.MIN_LENGTH,
                        message = "Senha deve ter no mínimo 8 caracteres.")
                String password) {

    @Override
    public String toString() {
        return "ActivateAccessRequest[token=[REDACTED], password=[REDACTED]]";
    }
}

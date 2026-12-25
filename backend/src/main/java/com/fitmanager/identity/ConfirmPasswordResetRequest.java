package com.fitmanager.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload público de confirmação de recuperação de senha; omite segredos em {@code toString()}. */
public record ConfirmPasswordResetRequest(
        @NotBlank(message = "Token de recuperação é obrigatório.")
                @Size(max = 512, message = "Token de recuperação excede o tamanho máximo permitido.")
                String token,
        @NotBlank(message = "Nova senha é obrigatória.")
                @Size(max = 256, message = "Nova senha excede o tamanho máximo permitido.")
                String newPassword) {

    @Override
    public String toString() {
        return "ConfirmPasswordResetRequest[token=[REDACTED], newPassword=[REDACTED]]";
    }
}

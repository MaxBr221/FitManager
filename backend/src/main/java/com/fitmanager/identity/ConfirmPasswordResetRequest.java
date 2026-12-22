package com.fitmanager.identity;

import jakarta.validation.constraints.NotBlank;

/** Payload público de confirmação de recuperação de senha; omite segredos em {@code toString()}. */
public record ConfirmPasswordResetRequest(
        @NotBlank(message = "Token de recuperação é obrigatório.") String token,
        @NotBlank(message = "Nova senha é obrigatória.") String newPassword) {

    @Override
    public String toString() {
        return "ConfirmPasswordResetRequest[token=[REDACTED], newPassword=[REDACTED]]";
    }
}

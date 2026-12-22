package com.fitmanager.identity;

import jakarta.validation.constraints.NotBlank;

/** Payload de troca autenticada de senha; omite segredos em {@code toString()} (AUT-10). */
public record ChangePasswordRequest(
        @NotBlank(message = "Senha atual é obrigatória.") String currentPassword,
        @NotBlank(message = "Nova senha é obrigatória.") String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=[REDACTED], newPassword=[REDACTED]]";
    }
}

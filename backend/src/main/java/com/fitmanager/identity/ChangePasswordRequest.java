package com.fitmanager.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload de troca autenticada de senha; omite segredos em {@code toString()} (AUT-10). */
public record ChangePasswordRequest(
        @NotBlank(message = "Senha atual é obrigatória.")
                @Size(max = 256, message = "Senha atual excede o tamanho máximo permitido.")
                String currentPassword,
        @NotBlank(message = "Nova senha é obrigatória.")
                @Size(max = 256, message = "Nova senha excede o tamanho máximo permitido.")
                String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=[REDACTED], newPassword=[REDACTED]]";
    }
}

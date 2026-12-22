package com.fitmanager.identity;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload público de solicitação de recuperação de senha (AUT-10). */
public record RequestPasswordResetRequest(
        @NotBlank(message = "E-mail é obrigatório.")
                @Email(
                        regexp = DomainText.EMAIL_REGEX,
                        message = "E-mail deve ser válido.")
                @Size(max = 254, message = "E-mail deve ter no máximo 254 caracteres.")
                String email) {

    @Override
    public String toString() {
        return "RequestPasswordResetRequest[email=[REDACTED]]";
    }
}

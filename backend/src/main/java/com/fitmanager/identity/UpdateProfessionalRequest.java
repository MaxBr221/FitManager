package com.fitmanager.identity;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload para atualização cadastral básica de profissional vinculado. */
public record UpdateProfessionalRequest(
        @NotBlank(message = "Nome do profissional é obrigatório.")
                @Size(
                        max = DomainText.MAX_NAME_LENGTH,
                        message = "Nome do profissional deve ter no máximo 120 caracteres.")
                String name) {

    public UpdateProfessionalRequest {
        name = DomainText.normalizeOptional(name);
    }

    public UpdateProfessionalCommand toCommand() {
        return new UpdateProfessionalCommand(name);
    }

    @Override
    public String toString() {
        return "UpdateProfessionalRequest[redacted]";
    }
}

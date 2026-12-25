package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload para criação de vínculo entre profissional e academia. */
public record LinkProfessionalRequest(
        @NotBlank(message = "Nome do profissional é obrigatório.")
                @Size(
                        max = DomainText.MAX_NAME_LENGTH,
                        message = "Nome do profissional deve ter no máximo 120 caracteres.")
                String name,
        @NotBlank(message = "E-mail do profissional é obrigatório.")
                @Email(
                        regexp = DomainText.EMAIL_REGEX,
                        message = "E-mail do profissional deve ser válido.")
                @Size(
                        max = DomainText.MAX_EMAIL_LENGTH,
                        message = "E-mail do profissional deve ter no máximo 254 caracteres.")
                String email) {

    public LinkProfessionalRequest {
        name = DomainText.normalizeOptional(name);
        email = DomainText.normalizeOptional(email);
    }

    public ProvisionAcademyAccessCommand toCommand() {
        return new ProvisionAcademyAccessCommand(name, email, MembershipRole.PROFESSIONAL);
    }

    @Override
    public String toString() {
        return "LinkProfessionalRequest[redacted]";
    }
}

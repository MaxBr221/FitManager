package com.fitmanager.academy;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload para criação e atualização cadastral de academia pelo administrador da plataforma. */
public record SaveAcademyRequest(
        @NotBlank(message = "Nome da academia é obrigatório.")
                @Size(
                        max = Academy.MAX_NAME_LENGTH,
                        message = "Nome da academia deve ter no máximo 120 caracteres.")
                String name,
        @Email(
                        regexp = Academy.EMAIL_REGEX,
                        message = "E-mail da academia deve ser válido.")
                @Size(
                        max = Academy.MAX_EMAIL_LENGTH,
                        message = "E-mail da academia deve ter no máximo 254 caracteres.")
                String email,
        @Size(
                        max = Academy.MAX_PHONE_LENGTH,
                        message = "Telefone da academia deve ter no máximo 30 caracteres.")
                String phone,
        @Size(
                        max = Academy.MAX_ADDRESS_LENGTH,
                        message = "Endereço da academia deve ter no máximo 255 caracteres.")
                String address) {

    public SaveAcademyRequest {
        name = DomainText.normalizeOptional(name);
        email = DomainText.normalizeOptional(email);
        phone = DomainText.normalizeOptional(phone);
        address = DomainText.normalizeOptional(address);
    }

    public SaveAcademyCommand toCommand() {
        return new SaveAcademyCommand(name, email, phone, address);
    }

    @Override
    public String toString() {
        return "SaveAcademyRequest[redacted]";
    }
}

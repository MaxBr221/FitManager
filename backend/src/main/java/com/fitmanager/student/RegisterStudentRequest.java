package com.fitmanager.student;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para cadastro básico de aluno por profissional ativo (ALU-01); omite dados
 * pessoais em {@code toString()}.
 */
public record RegisterStudentRequest(
        @NotBlank(message = "Nome do aluno é obrigatório.")
                @Size(
                        max = Student.MAX_NAME_LENGTH,
                        message = "Nome do aluno deve ter no máximo 120 caracteres.")
                String name,
        @NotBlank(message = "E-mail do aluno é obrigatório.")
                @Email(
                        regexp = Student.EMAIL_REGEX,
                        message = "E-mail do aluno deve ser válido.")
                @Size(
                        max = Student.MAX_EMAIL_LENGTH,
                        message = "E-mail do aluno deve ter no máximo 254 caracteres.")
                String email,
        @Size(
                        max = Student.MAX_PHONE_LENGTH,
                        message = "Telefone do aluno deve ter no máximo 30 caracteres.")
                String phone) {

    public RegisterStudentRequest {
        name = DomainText.normalizeOptional(name);
        email = DomainText.normalizeOptional(email);
        phone = DomainText.normalizeOptional(phone);
    }

    public RegisterStudentCommand toCommand() {
        return new RegisterStudentCommand(name, email, phone);
    }

    @Override
    public String toString() {
        return "RegisterStudentRequest[hasPhone=" + (phone != null) + "]";
    }
}

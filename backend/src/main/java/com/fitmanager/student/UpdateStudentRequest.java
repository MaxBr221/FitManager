package com.fitmanager.student;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para atualização cadastral básica de aluno por profissional ativo (ALU-02);
 * omite dados pessoais em {@code toString()}.
 */
public record UpdateStudentRequest(
        @NotBlank(message = "Nome do aluno é obrigatório.")
                @Size(
                        max = Student.MAX_NAME_LENGTH,
                        message = "Nome do aluno deve ter no máximo 120 caracteres.")
                String name,
        @Size(
                        max = Student.MAX_PHONE_LENGTH,
                        message = "Telefone do aluno deve ter no máximo 30 caracteres.")
                String phone) {

    public UpdateStudentRequest {
        name = DomainText.normalizeOptional(name);
        phone = DomainText.normalizeOptional(phone);
    }

    public UpdateStudentCommand toCommand() {
        return new UpdateStudentCommand(name, phone);
    }

    @Override
    public String toString() {
        return "UpdateStudentRequest[hasPhone=" + (phone != null) + "]";
    }
}

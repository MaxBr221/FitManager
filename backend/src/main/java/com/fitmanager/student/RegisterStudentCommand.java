package com.fitmanager.student;

/**
 * Dados normalizados para cadastro de um aluno em uma academia; omite dados pessoais em {@code
 * toString()}.
 */
public record RegisterStudentCommand(String name, String email, String phone) {

    public RegisterStudentCommand {
        name = Student.normalizeName(name);
        email = Student.normalizeEmail(email);
        phone = Student.normalizePhone(phone);
    }

    @Override
    public String toString() {
        return "RegisterStudentCommand[hasPhone=" + (phone != null) + "]";
    }
}

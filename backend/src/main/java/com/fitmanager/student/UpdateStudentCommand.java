package com.fitmanager.student;

/**
 * Dados normalizados para atualização cadastral básica de aluno em uma academia (ALU-02); omite
 * dados pessoais em {@code toString()}.
 */
public record UpdateStudentCommand(String name, String phone) {

    public UpdateStudentCommand {
        name = Student.normalizeName(name);
        phone = Student.normalizePhone(phone);
    }

    @Override
    public String toString() {
        return "UpdateStudentCommand[hasPhone=" + (phone != null) + "]";
    }
}

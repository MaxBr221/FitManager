package com.fitmanager.identity;

/** Dados normalizados para atualização cadastral básica de profissional vinculado. */
public record UpdateProfessionalCommand(String name) {

    public UpdateProfessionalCommand {
        name = User.normalizeName(name);
    }

    @Override
    public String toString() {
        return "UpdateProfessionalCommand[redacted]";
    }
}

package com.fitmanager.identity;

/** Resposta neutra anti-enumeração ao solicitar recuperação de senha (AUT-10). */
public record PasswordResetRequestedResponse(String message) {

    public static final String NEUTRAL_MESSAGE =
            "Se o e-mail informado corresponder a uma conta ativa, enviaremos instruções para"
                    + " redefinir a senha.";

    public static PasswordResetRequestedResponse neutral() {
        return new PasswordResetRequestedResponse(NEUTRAL_MESSAGE);
    }
}

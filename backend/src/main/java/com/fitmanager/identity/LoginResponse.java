package com.fitmanager.identity;

/** Resposta de login com token Bearer JWT e resumo seguro do usuário; omite token no {@code toString()}. */
public record LoginResponse(
        String accessToken, String tokenType, long expiresIn, AuthenticatedUserResponse user) {

    public static LoginResponse from(LoginResult result) {
        return new LoginResponse(
                result.accessToken().token(),
                result.accessToken().tokenType(),
                result.accessToken().expiresInSeconds(),
                AuthenticatedUserResponse.from(result.user()));
    }

    @Override
    public String toString() {
        return "LoginResponse[accessToken=[REDACTED], tokenType="
                + tokenType
                + ", expiresIn="
                + expiresIn
                + ", userId="
                + (user != null ? user.id() : null)
                + "]";
    }
}

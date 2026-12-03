package com.fitmanager.security;

/** Token de acesso emitido; omite o JWT bruto em {@code toString()}. */
public record IssuedAccessToken(String token, String tokenType, long expiresInSeconds) {

    @Override
    public String toString() {
        return "IssuedAccessToken[token=[REDACTED], tokenType="
                + tokenType
                + ", expiresInSeconds="
                + expiresInSeconds
                + "]";
    }
}

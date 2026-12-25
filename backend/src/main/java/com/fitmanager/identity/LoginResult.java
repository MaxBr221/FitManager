package com.fitmanager.identity;

import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.IssuedAccessToken;

/** Resultado interno do login contendo token JWT emitido e identidade autenticada. */
public record LoginResult(IssuedAccessToken accessToken, AuthenticatedUser user) {

    @Override
    public String toString() {
        return "LoginResult[user=" + user + "]";
    }
}

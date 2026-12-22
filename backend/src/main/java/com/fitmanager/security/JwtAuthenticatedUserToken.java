package com.fitmanager.security;

import java.util.Objects;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Token de autenticação stateless mantendo {@link AuthenticatedUser} como principal e o {@link Jwt}
 * validado acessível após {@code ProviderManager#eraseCredentials()} (AUT-11).
 */
public final class JwtAuthenticatedUserToken extends AbstractAuthenticationToken {

    private final AuthenticatedUser principal;
    private final Jwt token;

    public JwtAuthenticatedUserToken(AuthenticatedUser principal, Jwt token) {
        super(Objects.requireNonNull(principal, "principal não pode ser nulo.").getAuthorities());
        this.principal = principal;
        this.token = Objects.requireNonNull(token, "token não pode ser nulo.");
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public AuthenticatedUser getPrincipal() {
        return principal;
    }

    public Jwt getToken() {
        return token;
    }

    @Override
    public void eraseCredentials() {
        // Sem credencial de senha armazenada; os metadados do Jwt são necessários no logout por jti.
    }
}

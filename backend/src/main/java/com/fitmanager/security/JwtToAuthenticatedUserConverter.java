package com.fitmanager.security;

import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Converte um JWT validado no {@link AuthenticatedUser} atualizado no servidor (ADR-0002),
 * garantindo bloqueio imediato de contas desativadas.
 */
public class JwtToAuthenticatedUserConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private final FitManagerUserDetailsService userDetailsService;

    public JwtToAuthenticatedUserConverter(FitManagerUserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID userId;
        try {
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                throw new InvalidBearerTokenException("Token de autenticação inválido.");
            }
            userId = UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new InvalidBearerTokenException("Token de autenticação inválido.", ex);
        }

        try {
            AuthenticatedUser authenticatedUser = userDetailsService.loadActiveUserById(userId);
            return UsernamePasswordAuthenticationToken.authenticated(
                    authenticatedUser, jwt, authenticatedUser.getAuthorities());
        } catch (UsernameNotFoundException ex) {
            throw new InvalidBearerTokenException("Credencial de autenticação inválida ou inativa.", ex);
        }
    }
}

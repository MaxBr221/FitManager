package com.fitmanager.security;

import com.fitmanager.identity.RevokedAccessTokenRepository;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Converte um JWT validado no {@link AuthenticatedUser} atualizado no servidor (ADR-0002),
 * verificando estado ativo, revogação individual ({@code jti}) e versão global ({@code tv},
 * AUT-11).
 */
public class JwtToAuthenticatedUserConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private final FitManagerUserDetailsService userDetailsService;
    private final RevokedAccessTokenRepository revokedTokenRepository;

    public JwtToAuthenticatedUserConverter(FitManagerUserDetailsService userDetailsService) {
        this(userDetailsService, null);
    }

    public JwtToAuthenticatedUserConverter(
            FitManagerUserDetailsService userDetailsService,
            RevokedAccessTokenRepository revokedTokenRepository) {
        this.userDetailsService = userDetailsService;
        this.revokedTokenRepository = revokedTokenRepository;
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

        if (revokedTokenRepository != null) {
            String jti = jwt.getId();
            if (jti == null || jti.isBlank()) {
                throw new InvalidBearerTokenException("Token de autenticação inválido.");
            }
            if (revokedTokenRepository.existsById(jti)) {
                throw new InvalidBearerTokenException("Token de autenticação revogado.");
            }
        }

        try {
            AuthenticatedUser authenticatedUser = userDetailsService.loadActiveUserById(userId);
            if (revokedTokenRepository != null) {
                Object tvClaim = jwt.getClaims().get(JwtTokenService.TOKEN_VERSION_CLAIM);
                if (!isExactTokenVersion(tvClaim, authenticatedUser.getTokenVersion())) {
                    throw new InvalidBearerTokenException("Token de autenticação revogado.");
                }
            }
            return new JwtAuthenticatedUserToken(authenticatedUser, jwt);
        } catch (UsernameNotFoundException ex) {
            throw new InvalidBearerTokenException(
                    "Credencial de autenticação inválida ou inativa.", ex);
        }
    }

    private static boolean isExactTokenVersion(Object tvClaim, long expected) {
        if (tvClaim instanceof Long value) {
            return value == expected;
        }
        if (tvClaim instanceof Integer value) {
            return value.longValue() == expected;
        }
        return false;
    }
}

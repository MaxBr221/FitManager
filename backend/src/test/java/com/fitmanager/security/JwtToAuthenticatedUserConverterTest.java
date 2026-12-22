package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.RevokedAccessTokenRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

@Tag("unit")
class JwtToAuthenticatedUserConverterTest {

    private final FitManagerUserDetailsService userDetailsService =
            mock(FitManagerUserDetailsService.class);
    private final JwtToAuthenticatedUserConverter converter =
            new JwtToAuthenticatedUserConverter(userDetailsService);

    private Jwt buildJwt(String subject) {
        Jwt.Builder builder =
                Jwt.withTokenValue("encoded-jwt")
                        .header("alg", "HS256")
                        .issuedAt(Instant.parse("2026-12-03T16:00:00Z"))
                        .expiresAt(Instant.parse("2026-12-03T17:00:00Z"))
                        .claim("iss", "fitmanager-api");
        if (subject != null) {
            builder.subject(subject);
        }
        return builder.build();
    }

    @Test
    void convertsValidJwtSubjectIntoAuthenticatedUserTokenWithServerAuthorities() {
        Academy academy = Academy.create("FitManager Matriz");
        User user =
                User.createActive(
                        "Ana",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(user, academy, MembershipRole.PROFESSIONAL);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of(membership));

        when(userDetailsService.loadActiveUserById(user.getId())).thenReturn(principal);

        AbstractAuthenticationToken authentication =
                converter.convert(buildJwt(user.getId().toString()));

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isEqualTo(principal);
        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_PROFESSIONAL");
    }

    @Test
    void rejectsMissingBlankOrMalformedSubjectWithoutQueryingUserDetailsService() {
        assertThatThrownBy(() -> converter.convert(buildJwt(null)))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() -> converter.convert(buildJwt("  ")))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() -> converter.convert(buildJwt("not-a-uuid")))
                .isInstanceOf(InvalidBearerTokenException.class);

        verifyNoInteractions(userDetailsService);
    }

    @Test
    void rejectsInactiveOrMissingUserLoadedBySubject() {
        User user =
                User.createActive(
                        "Ana",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        when(userDetailsService.loadActiveUserById(user.getId()))
                .thenThrow(new UsernameNotFoundException("Usuário inativo."));

        assertThatThrownBy(() -> converter.convert(buildJwt(user.getId().toString())))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void rejectsRevokedJtiAndMismatchedOrMissingTokenVersionWhenRevocationRepositoryIsActive() {
        RevokedAccessTokenRepository revokedRepo = mock(RevokedAccessTokenRepository.class);
        JwtToAuthenticatedUserConverter strictConverter =
                new JwtToAuthenticatedUserConverter(userDetailsService, revokedRepo);
        User user =
                User.createActive(
                        "Ana", "ana@fitmanager.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        user.revokeAllTokens(Instant.parse("2026-12-03T16:05:00Z"));
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        when(userDetailsService.loadActiveUserById(user.getId())).thenReturn(principal);

        Jwt revokedJwt =
                Jwt.withTokenValue("tok")
                        .header("alg", "HS256")
                        .subject(user.getId().toString())
                        .jti("revoked-jti")
                        .claim(JwtTokenService.TOKEN_VERSION_CLAIM, 1L)
                        .build();
        when(revokedRepo.existsById("revoked-jti")).thenReturn(true);
        assertThatThrownBy(() -> strictConverter.convert(revokedJwt))
                .isInstanceOf(InvalidBearerTokenException.class);

        Jwt staleTvJwt =
                Jwt.withTokenValue("tok")
                        .header("alg", "HS256")
                        .subject(user.getId().toString())
                        .jti("active-jti")
                        .claim(JwtTokenService.TOKEN_VERSION_CLAIM, 0L)
                        .build();
        when(revokedRepo.existsById("active-jti")).thenReturn(false);
        assertThatThrownBy(() -> strictConverter.convert(staleTvJwt))
                .isInstanceOf(InvalidBearerTokenException.class);

        Jwt missingTvJwt =
                Jwt.withTokenValue("tok")
                        .header("alg", "HS256")
                        .subject(user.getId().toString())
                        .jti("no-tv-jti")
                        .build();
        when(revokedRepo.existsById("no-tv-jti")).thenReturn(false);
        assertThatThrownBy(() -> strictConverter.convert(missingTvJwt))
                .isInstanceOf(InvalidBearerTokenException.class);

        Jwt validJwt =
                Jwt.withTokenValue("tok")
                        .header("alg", "HS256")
                        .subject(user.getId().toString())
                        .jti("fresh-jti")
                        .claim(JwtTokenService.TOKEN_VERSION_CLAIM, 1L)
                        .build();
        when(revokedRepo.existsById("fresh-jti")).thenReturn(false);
        assertThat(strictConverter.convert(validJwt).isAuthenticated()).isTrue();
    }
}

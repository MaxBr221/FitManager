package com.fitmanager.security;

import com.fitmanager.identity.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Emite tokens JWT assinados em HS256 com claims mínimas de identidade autenticada. */
@Service
public class JwtTokenService {

    private static final String TOKEN_TYPE_BEARER = "Bearer";

    private final JwtEncoder jwtEncoder;
    private final AuthProperties authProperties;
    private final Clock clock;

    public JwtTokenService(
            JwtEncoder jwtEncoder, AuthProperties authProperties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.authProperties = authProperties;
        this.clock = clock;
    }

    public IssuedAccessToken issueAccessToken(UUID userId, String email) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email não pode ser nulo ou vazio.");
        }

        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(authProperties.jwtExpiration());
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims =
                JwtClaimsSet.builder()
                        .issuer(authProperties.jwtIssuer())
                        .issuedAt(now)
                        .expiresAt(expiresAt)
                        .subject(userId.toString())
                        .id(UUID.randomUUID().toString())
                        .claim("email", email)
                        .build();

        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedAccessToken(
                token, TOKEN_TYPE_BEARER, authProperties.jwtExpiration().toSeconds());
    }
}

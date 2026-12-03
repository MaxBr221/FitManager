package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.identity.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

@Tag("unit")
class JwtTokenServiceTest {

    private static final String VALID_SECRET = "fitmanager-test-jwt-secret-key-min-32-bytes-long";
    private static final String OTHER_SECRET = "another-secret-key-with-at-least-32-bytes-here!";
    private static final Instant BASE_NOW = Instant.parse("2026-12-03T16:00:00Z");

    @Test
    void issuesAndDecodesHs256JwtWithExpectedClaimsAndExpiresDeterministically() {
        AtomicReference<Instant> current = new AtomicReference<>(BASE_NOW);
        Clock mutableClock =
                new Clock() {
                    @Override
                    public ZoneId getZone() {
                        return ZoneOffset.UTC;
                    }

                    @Override
                    public Clock withZone(ZoneId zone) {
                        return this;
                    }

                    @Override
                    public Instant instant() {
                        return current.get();
                    }
                };

        AuthProperties properties =
                new AuthProperties(
                        Duration.ofHours(48),
                        VALID_SECRET,
                        Duration.ofHours(1),
                        "fitmanager-api");
        JwtConfig jwtConfig = new JwtConfig();
        JwtEncoder encoder = jwtConfig.jwtEncoder(properties);
        JwtDecoder decoder = jwtConfig.jwtDecoder(properties, mutableClock);
        JwtTokenService tokenService = new JwtTokenService(encoder, properties, mutableClock);

        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        IssuedAccessToken issued = tokenService.issueAccessToken(userId, "ana@fitmanager.com");

        assertThat(issued.tokenType()).isEqualTo("Bearer");
        assertThat(issued.expiresInSeconds()).isEqualTo(3600L);
        assertThat(issued.token()).isNotBlank();

        Jwt decoded = decoder.decode(issued.token());
        assertThat(decoded.getHeaders().get("alg")).isEqualTo("HS256");
        assertThat(decoded.getSubject()).isEqualTo(userId.toString());
        assertThat(decoded.getClaimAsString("email")).isEqualTo("ana@fitmanager.com");
        assertThat(decoded.getClaimAsString("iss")).isEqualTo("fitmanager-api");
        assertThat(decoded.getId()).isNotBlank();
        assertThat(decoded.getIssuedAt()).isEqualTo(BASE_NOW);
        assertThat(decoded.getExpiresAt()).isEqualTo(BASE_NOW.plus(Duration.ofHours(1)));

        current.set(BASE_NOW.plus(Duration.ofHours(1)).plusSeconds(1));
        assertThatThrownBy(() -> decoder.decode(issued.token())).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsTamperedOrWrongSecretOrWrongIssuerJwt() {
        Clock clock = Clock.fixed(BASE_NOW, ZoneOffset.UTC);
        AuthProperties issuerProps =
                new AuthProperties(
                        Duration.ofHours(48), VALID_SECRET, Duration.ofHours(1), "fitmanager-api");
        JwtConfig jwtConfig = new JwtConfig();
        JwtTokenService tokenService =
                new JwtTokenService(jwtConfig.jwtEncoder(issuerProps), issuerProps, clock);

        String token =
                tokenService
                        .issueAccessToken(UUID.randomUUID(), "user@fitmanager.com")
                        .token();

        JwtDecoder wrongSecretDecoder =
                jwtConfig.jwtDecoder(
                        new AuthProperties(
                                Duration.ofHours(48),
                                OTHER_SECRET,
                                Duration.ofHours(1),
                                "fitmanager-api"),
                        clock);
        assertThatThrownBy(() -> wrongSecretDecoder.decode(token)).isInstanceOf(JwtException.class);

        JwtDecoder wrongIssuerDecoder =
                jwtConfig.jwtDecoder(
                        new AuthProperties(
                                Duration.ofHours(48),
                                VALID_SECRET,
                                Duration.ofHours(1),
                                "other-issuer"),
                        clock);
        assertThatThrownBy(() -> wrongIssuerDecoder.decode(token)).isInstanceOf(JwtException.class);

        JwtDecoder validDecoder = jwtConfig.jwtDecoder(issuerProps, clock);
        String tamperedToken = token.substring(0, token.length() - 2) + (token.endsWith("ab") ? "cd" : "ab");
        assertThatThrownBy(() -> validDecoder.decode(tamperedToken)).isInstanceOf(JwtException.class);

        String tokenWithoutExp =
                jwtConfig
                        .jwtEncoder(issuerProps)
                        .encode(
                                JwtEncoderParameters.from(
                                        JwsHeader.with(MacAlgorithm.HS256).build(),
                                        JwtClaimsSet.builder()
                                                .issuer("fitmanager-api")
                                                .issuedAt(BASE_NOW)
                                                .subject(UUID.randomUUID().toString())
                                                .build()))
                        .getTokenValue();
        assertThatThrownBy(() -> validDecoder.decode(tokenWithoutExp)).isInstanceOf(JwtException.class);
    }

    @Test
    void enforcesFailClosedJwtSecretStrengthAndMasksSecretInToString() {
        assertThatThrownBy(
                        () ->
                                new AuthProperties(
                                        Duration.ofHours(48),
                                        "short-secret",
                                        Duration.ofHours(1),
                                        "fitmanager-api"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 bytes");

        assertThatThrownBy(
                        () ->
                                new AuthProperties(
                                        Duration.ofHours(48),
                                        VALID_SECRET,
                                        Duration.ofMillis(500),
                                        "fitmanager-api"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1 segundo");

        AuthProperties properties =
                new AuthProperties(
                        Duration.ofHours(48), VALID_SECRET, Duration.ofHours(1), "fitmanager-api");
        assertThat(properties.toString()).doesNotContain(VALID_SECRET);
    }
}

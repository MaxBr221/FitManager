package com.fitmanager.security;

import com.fitmanager.identity.AuthProperties;
import com.fitmanager.identity.RevokedAccessTokenRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Configura codificação e validação Nimbus HS256 com relógio UTC e emissor validado. */
@Configuration
public class JwtConfig {

    @Bean
    public JwtEncoder jwtEncoder(AuthProperties authProperties) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(hmacSecretKey(authProperties)));
    }

    @Bean
    public JwtDecoder jwtDecoder(AuthProperties authProperties, Clock clock) {
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withSecretKey(hmacSecretKey(authProperties))
                        .macAlgorithm(MacAlgorithm.HS256)
                        .build();
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator(Duration.ZERO);
        timestampValidator.setClock(clock);
        String expectedIssuer = authProperties.jwtIssuer();
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        new JwtClaimValidator<>(JwtClaimNames.EXP, Objects::nonNull),
                        timestampValidator,
                        new JwtIssuerValidator(expectedIssuer)));
        return decoder;
    }

    @Bean
    @ConditionalOnBean(FitManagerUserDetailsService.class)
    public JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter(
            FitManagerUserDetailsService userDetailsService,
            ObjectProvider<RevokedAccessTokenRepository> revokedTokenRepositoryProvider) {
        return new JwtToAuthenticatedUserConverter(
                userDetailsService, revokedTokenRepositoryProvider.getIfAvailable());
    }

    private static SecretKey hmacSecretKey(AuthProperties authProperties) {
        return new SecretKeySpec(
                authProperties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}

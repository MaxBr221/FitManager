package com.fitmanager.identity;

import com.fitmanager.common.exception.UnauthorizedException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Revogação individual de JWTs ({@code jti}) no logout e invalidação global via {@code
 * users.token_version} (AUT-11).
 */
@Service
@Transactional
public class TokenRevocationService {

    private final RevokedAccessTokenRepository revokedTokenRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public TokenRevocationService(
            RevokedAccessTokenRepository revokedTokenRepository,
            UserRepository userRepository,
            Clock clock) {
        this.revokedTokenRepository =
                Objects.requireNonNull(
                        revokedTokenRepository, "revokedTokenRepository não pode ser nulo.");
        this.userRepository =
                Objects.requireNonNull(userRepository, "userRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public void revokeToken(UUID userId, String jti, Instant expiresAt) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        if (jti == null || jti.isBlank() || expiresAt == null) {
            return;
        }
        revokedTokenRepository.insertIfAbsent(jti, userId, expiresAt, Instant.now(clock));
    }

    public void revokeAllForUser(UUID userId) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        User user =
                userRepository
                        .findById(userId)
                        .filter(User::isActive)
                        .orElseThrow(
                                () ->
                                        new UnauthorizedException(
                                                "Token de autenticação ausente ou inválido."));
        user.revokeAllTokens(Instant.now(clock));
        userRepository.saveAndFlush(user);
    }
}

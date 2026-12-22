package com.fitmanager.identity;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.UnauthorizedException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de troca autenticada e recuperação de senha com tokens SHA-256 de uso único
 * (AUT-10).
 */
@Service
@Transactional
public class PasswordManagementService {

    static final String INVALID_RESET_TOKEN_MESSAGE = "Token de recuperação inválido ou expirado.";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetTokenDelivery tokenDelivery;
    private final PasswordResetProperties resetProperties;
    private final Clock clock;

    public PasswordManagementService(
            UserRepository userRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetTokenDelivery tokenDelivery,
            PasswordResetProperties resetProperties,
            Clock clock) {
        this.userRepository =
                Objects.requireNonNull(userRepository, "userRepository não pode ser nulo.");
        this.tokenRepository =
                Objects.requireNonNull(tokenRepository, "tokenRepository não pode ser nulo.");
        this.passwordEncoder =
                Objects.requireNonNull(passwordEncoder, "passwordEncoder não pode ser nulo.");
        this.tokenDelivery =
                Objects.requireNonNull(tokenDelivery, "tokenDelivery não pode ser nulo.");
        this.resetProperties =
                Objects.requireNonNull(resetProperties, "resetProperties não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public void changePassword(UUID actorUserId, String currentPassword, String newPassword) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        if (currentPassword == null || currentPassword.isBlank()) {
            throw new BusinessRuleException("Senha atual é obrigatória.");
        }
        PasswordPolicy.validateRawPassword(newPassword);

        User user =
                userRepository
                        .findById(actorUserId)
                        .filter(User::isActive)
                        .orElseThrow(
                                () ->
                                        new UnauthorizedException(
                                                "Token de autenticação ausente ou inválido."));
        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BusinessRuleException("Senha atual incorreta.");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BusinessRuleException("A nova senha deve ser diferente da senha atual.");
        }

        Instant now = Instant.now(clock);
        user.changePasswordHash(passwordEncoder.encode(newPassword), now);
        tokenRepository.revokeOpenTokensByUserId(user.getId(), now);
    }

    public void requestPasswordReset(String rawEmail) {
        String normalizedEmail = User.normalizeEmail(rawEmail);
        userRepository
                .findByEmailIgnoreCase(normalizedEmail)
                .filter(User::isActive)
                .ifPresent(
                        user -> {
                            Instant now = Instant.now(clock);
                            Instant expiresAt = now.plus(resetProperties.tokenTtl());
                            tokenRepository.revokeOpenTokensByUserId(user.getId(), now);

                            String rawToken = ActivationTokenCrypto.generateRawToken();
                            String tokenHash = ActivationTokenCrypto.sha256Hex(rawToken);
                            tokenRepository.saveAndFlush(
                                    PasswordResetToken.issue(user, tokenHash, expiresAt, now));
                            tokenDelivery.deliver(user.getEmail(), rawToken, expiresAt);
                        });
    }

    public void confirmPasswordReset(String rawToken, String newPassword) {
        PasswordPolicy.validateRawPassword(newPassword);
        if (rawToken == null || rawToken.isBlank()) {
            throw new BusinessRuleException(INVALID_RESET_TOKEN_MESSAGE);
        }

        String tokenHash = ActivationTokenCrypto.sha256Hex(rawToken.trim());
        PasswordResetToken token =
                tokenRepository
                        .findForUpdateWithUserByTokenHash(tokenHash)
                        .orElseThrow(() -> new BusinessRuleException(INVALID_RESET_TOKEN_MESSAGE));

        Instant now = Instant.now(clock);
        User user = token.getUser();
        if (!token.isUsableAt(now) || !user.isActive()) {
            throw new BusinessRuleException(INVALID_RESET_TOKEN_MESSAGE);
        }

        user.changePasswordHash(passwordEncoder.encode(newPassword), now);
        token.markUsed(now);
        tokenRepository.saveAndFlush(token);
        tokenRepository.revokeOpenTokensByUserId(user.getId(), now);
    }
}

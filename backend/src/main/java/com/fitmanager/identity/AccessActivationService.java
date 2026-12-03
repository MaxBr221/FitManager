package com.fitmanager.identity;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Valida convites de ativação e ativa a credencial do usuário com hash BCrypt. */
@Service
@Transactional
public class AccessActivationService {

    private final ActivationTokenRepository activationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AccessActivationService(
            ActivationTokenRepository activationTokenRepository,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.activationTokenRepository = activationTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    public ActivationResult activate(String rawToken, String rawPassword) {
        PasswordPolicy.validateRawPassword(rawPassword);

        if (rawToken == null || rawToken.isBlank()) {
            throw invalidTokenException();
        }

        String tokenHash = ActivationTokenCrypto.sha256Hex(rawToken.trim());
        ActivationToken token =
                activationTokenRepository
                        .findForUpdateWithUserByTokenHash(tokenHash)
                        .orElseThrow(AccessActivationService::invalidTokenException);

        Instant now = Instant.now(clock);
        if (!token.isUsableAt(now)) {
            throw invalidTokenException();
        }

        User user = token.getUser();
        if (user.getStatus() != UserStatus.PENDING_ACTIVATION) {
            throw invalidTokenException();
        }

        String encodedHash = passwordEncoder.encode(rawPassword);
        user.activateWithPasswordHash(encodedHash);
        token.markUsed(now);
        activationTokenRepository.revokeOpenTokensByUserId(user.getId(), now);

        return new ActivationResult(user.getId(), user.getEmail(), user.getStatus(), now);
    }

    private static BusinessRuleException invalidTokenException() {
        return new BusinessRuleException("Token de ativação inválido ou expirado.");
    }
}

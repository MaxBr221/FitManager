package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

@Tag("unit")
class AccessActivationServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final String VALID_PASSWORD = "SenhaForte!123";
    private static final String VALID_HASH = TestPasswordHashes.VALID_BCRYPT_HASH;

    private final ActivationTokenRepository tokenRepository =
            mock(ActivationTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private final AccessActivationService service =
            new AccessActivationService(tokenRepository, passwordEncoder, clock);

    @Test
    void activatesPendingUserMarksTokenUsedAndRevokesOtherOpenTokens() {
        User user =
                User.createPendingActivation(
                        "Ana Silva", "ana@academia.com", false, FIXED_NOW.minusSeconds(60));
        String rawToken = "convite-valido-123";
        String tokenHash = ActivationTokenCrypto.sha256Hex(rawToken);
        ActivationToken token =
                ActivationToken.issue(
                        user,
                        tokenHash,
                        FIXED_NOW.plus(Duration.ofHours(2)),
                        FIXED_NOW.minusSeconds(60));

        when(tokenRepository.findForUpdateWithUserByTokenHash(tokenHash))
                .thenReturn(Optional.of(token));
        when(passwordEncoder.encode(VALID_PASSWORD)).thenReturn(VALID_HASH);

        ActivationResult result = service.activate("  " + rawToken + "  ", VALID_PASSWORD);

        assertThat(result.userId()).isEqualTo(user.getId());
        assertThat(result.email()).isEqualTo("ana@academia.com");
        assertThat(result.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(result.activatedAt()).isEqualTo(FIXED_NOW);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getPasswordHash()).isEqualTo(VALID_HASH);
        assertThat(token.getUsedAt()).isEqualTo(FIXED_NOW);
        verify(passwordEncoder).encode(VALID_PASSWORD);
        verify(tokenRepository).revokeOpenTokensByUserId(user.getId(), FIXED_NOW);
    }

    @Test
    void rejectsInvalidPasswordPolicyBeforeQueryingToken() {
        assertThatThrownBy(() -> service.activate("qualquer-token", "curta"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.activate("qualquer-token", "a".repeat(73)))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(tokenRepository, passwordEncoder);
    }

    @Test
    void rejectsNullOrBlankTokenWithoutQueryingRepository() {
        for (String token : new String[] {null, "", "   "}) {
            assertThatThrownBy(() -> service.activate(token, VALID_PASSWORD))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Token de ativação inválido ou expirado.");
        }

        verifyNoInteractions(tokenRepository, passwordEncoder);
    }

    @Test
    void rejectsUnknownTokenAfterHashingWithUniformMessage() {
        String missingHash = ActivationTokenCrypto.sha256Hex("inexistente");
        when(tokenRepository.findForUpdateWithUserByTokenHash(missingHash))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.activate("inexistente", VALID_PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");

        verify(tokenRepository).findForUpdateWithUserByTokenHash(missingHash);
        verifyNoInteractions(passwordEncoder);
        verify(tokenRepository, never()).revokeOpenTokensByUserId(any(), any());
    }

    @Test
    void rejectsExpiredBoundaryAndAlreadyUsedTokenWithoutEncodingPassword() {
        User user =
                User.createPendingActivation(
                        "Ana", "ana@academia.com", false, FIXED_NOW.minus(Duration.ofHours(5)));
        String rawExpired = "expirado-no-limite";
        String expiredHash = ActivationTokenCrypto.sha256Hex(rawExpired);
        ActivationToken expiredAtBoundary =
                ActivationToken.issue(
                        user, expiredHash, FIXED_NOW, FIXED_NOW.minus(Duration.ofHours(1)));

        String rawUsed = "usado";
        String usedHash = ActivationTokenCrypto.sha256Hex(rawUsed);
        ActivationToken usedToken =
                ActivationToken.issue(
                        user,
                        usedHash,
                        FIXED_NOW.plus(Duration.ofHours(1)),
                        FIXED_NOW.minus(Duration.ofHours(1)));
        usedToken.markUsed(FIXED_NOW.minusSeconds(30));

        when(tokenRepository.findForUpdateWithUserByTokenHash(expiredHash))
                .thenReturn(Optional.of(expiredAtBoundary));
        when(tokenRepository.findForUpdateWithUserByTokenHash(usedHash))
                .thenReturn(Optional.of(usedToken));

        assertThatThrownBy(() -> service.activate(rawExpired, VALID_PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");
        assertThatThrownBy(() -> service.activate(rawUsed, VALID_PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");

        verifyNoInteractions(passwordEncoder);
        verify(tokenRepository, never()).revokeOpenTokensByUserId(any(), any());
    }

    @Test
    void rejectsTokenWhenUserIsNoLongerPendingActivation() {
        User activeUser = User.createActive("Ana", "ana@academia.com", VALID_HASH, false);
        String rawToken = "usuario-ja-ativo";
        String tokenHash = ActivationTokenCrypto.sha256Hex(rawToken);
        ActivationToken token =
                ActivationToken.issue(
                        activeUser,
                        tokenHash,
                        FIXED_NOW.plus(Duration.ofHours(1)),
                        FIXED_NOW.minusSeconds(60));

        when(tokenRepository.findForUpdateWithUserByTokenHash(tokenHash))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.activate(rawToken, VALID_PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");

        assertThat(token.getUsedAt()).isNull();
        verifyNoInteractions(passwordEncoder);
        verify(tokenRepository, never()).revokeOpenTokensByUserId(any(), any());
    }
}

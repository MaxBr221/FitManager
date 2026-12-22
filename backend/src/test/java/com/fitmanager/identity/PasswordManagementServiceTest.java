package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

@Tag("unit")
class PasswordManagementServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-22T01:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private UserRepository userRepository;
    private PasswordResetTokenRepository tokenRepository;
    private PasswordEncoder passwordEncoder;
    private PasswordResetTokenDelivery tokenDelivery;
    private PasswordManagementService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        tokenRepository = mock(PasswordResetTokenRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        tokenDelivery = mock(PasswordResetTokenDelivery.class);
        service =
                new PasswordManagementService(
                        userRepository,
                        tokenRepository,
                        passwordEncoder,
                        tokenDelivery,
                        new PasswordResetProperties(Duration.ofHours(1)),
                        FIXED_CLOCK);
    }

    @Test
    void changesPasswordForActiveUserAndRevokesOpenResetTokens() {
        User user =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass!1", TestPasswordHashes.VALID_BCRYPT_HASH))
                .thenReturn(true);
        when(passwordEncoder.matches("NewPass!2", TestPasswordHashes.VALID_BCRYPT_HASH))
                .thenReturn(false);
        when(passwordEncoder.encode("NewPass!2"))
                .thenReturn(TestPasswordHashes.ALTERNATE_BCRYPT_HASH);

        service.changePassword(user.getId(), "OldPass!1", "NewPass!2");

        assertThat(user.getPasswordHash()).isEqualTo(TestPasswordHashes.ALTERNATE_BCRYPT_HASH);
        assertThat(user.getUpdatedAt()).isEqualTo(FIXED_NOW);
        verify(tokenRepository).revokeOpenTokensByUserId(user.getId(), FIXED_NOW);
    }

    @Test
    void rejectsWrongCurrentPasswordSamePasswordAndInvalidPolicyOnChange() {
        User user =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Wrong!111", TestPasswordHashes.VALID_BCRYPT_HASH))
                .thenReturn(false);
        when(passwordEncoder.matches("SamePass!1", TestPasswordHashes.VALID_BCRYPT_HASH))
                .thenReturn(true);

        assertThatThrownBy(() -> service.changePassword(user.getId(), "Wrong!111", "NewPass!2"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.changePassword(user.getId(), "SamePass!1", "SamePass!1"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.changePassword(user.getId(), "SamePass!1", "short"))
                .isInstanceOf(BusinessRuleException.class);
        verify(tokenRepository, never()).revokeOpenTokensByUserId(any(), any());
    }

    @Test
    void requestsResetTokenSilentlyForMissingPendingAndInactiveAccounts() {
        when(userRepository.findByEmailIgnoreCase("missing@fit.com"))
                .thenReturn(Optional.empty());
        User pending = User.createPendingActivation("P", "pend@fit.com", false, FIXED_NOW);
        when(userRepository.findByEmailIgnoreCase("pend@fit.com"))
                .thenReturn(Optional.of(pending));
        User inactive =
                User.createActive(
                        "I", "inact@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        inactive.deactivate(FIXED_NOW);
        when(userRepository.findByEmailIgnoreCase("inact@fit.com"))
                .thenReturn(Optional.of(inactive));

        service.requestPasswordReset("missing@fit.com");
        service.requestPasswordReset("pend@fit.com");
        service.requestPasswordReset("inact@fit.com");

        verifyNoInteractions(tokenDelivery);
        verify(tokenRepository, never()).saveAndFlush(any());
    }

    @Test
    void issuesHashedResetTokenRevokingPreviousAndConfirmUpdatesPassword() {
        User active =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        when(userRepository.findByEmailIgnoreCase("ana@fit.com")).thenReturn(Optional.of(active));

        service.requestPasswordReset("  ANA@FIT.COM  ");

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PasswordResetToken> savedCaptor =
                ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).revokeOpenTokensByUserId(active.getId(), FIXED_NOW);
        verify(tokenRepository).saveAndFlush(savedCaptor.capture());
        verify(tokenDelivery)
                .deliver(
                        eq("ana@fit.com"),
                        rawTokenCaptor.capture(),
                        eq(FIXED_NOW.plus(Duration.ofHours(1))));

        String rawToken = rawTokenCaptor.getValue();
        PasswordResetToken saved = savedCaptor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo(ActivationTokenCrypto.sha256Hex(rawToken));
        assertThat(saved.getTokenHash()).isNotEqualTo(rawToken);

        when(tokenRepository.findForUpdateWithUserByTokenHash(saved.getTokenHash()))
                .thenReturn(Optional.of(saved));
        when(passwordEncoder.encode("Recovered!9"))
                .thenReturn(TestPasswordHashes.ALTERNATE_BCRYPT_HASH);

        service.confirmPasswordReset(rawToken, "Recovered!9");

        assertThat(active.getPasswordHash()).isEqualTo(TestPasswordHashes.ALTERNATE_BCRYPT_HASH);
        assertThat(saved.getUsedAt()).isEqualTo(FIXED_NOW);
        verify(tokenRepository, org.mockito.Mockito.times(2))
                .revokeOpenTokensByUserId(active.getId(), FIXED_NOW);
    }

    @Test
    void rejectsExpiredUsedInactiveTokenAndInactiveUserOnChangePassword() {
        User active =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        String rawToken = "opaque-token-value";
        String hash = ActivationTokenCrypto.sha256Hex(rawToken);
        PasswordResetToken expired =
                PasswordResetToken.issue(
                        active,
                        hash,
                        FIXED_NOW.minusSeconds(10),
                        FIXED_NOW.minusSeconds(3610));
        when(tokenRepository.findForUpdateWithUserByTokenHash(hash))
                .thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.confirmPasswordReset(rawToken, "ValidPass!1"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de recuperação inválido ou expirado.");

        PasswordResetToken used =
                PasswordResetToken.issue(
                        active, hash, FIXED_NOW.plusSeconds(600), FIXED_NOW.minusSeconds(60));
        used.markUsed(FIXED_NOW.minusSeconds(30));
        when(tokenRepository.findForUpdateWithUserByTokenHash(hash)).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> service.confirmPasswordReset(rawToken, "ValidPass!1"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de recuperação inválido ou expirado.");

        User inactive =
                User.createActive(
                        "Inat", "inat@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        inactive.deactivate(FIXED_NOW);
        PasswordResetToken forInactive =
                PasswordResetToken.issue(
                        inactive, hash, FIXED_NOW.plusSeconds(600), FIXED_NOW.minusSeconds(60));
        when(tokenRepository.findForUpdateWithUserByTokenHash(hash))
                .thenReturn(Optional.of(forInactive));
        assertThatThrownBy(() -> service.confirmPasswordReset(rawToken, "ValidPass!1"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de recuperação inválido ou expirado.");

        when(userRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));
        assertThatThrownBy(() -> service.changePassword(inactive.getId(), "OldPass!1", "NewPass!2"))
                .isInstanceOf(UnauthorizedException.class);
    }
}

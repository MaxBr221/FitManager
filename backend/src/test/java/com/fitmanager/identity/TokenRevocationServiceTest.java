package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class TokenRevocationServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-22T02:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private RevokedAccessTokenRepository revokedTokenRepository;
    private UserRepository userRepository;
    private TokenRevocationService service;

    @BeforeEach
    void setUp() {
        revokedTokenRepository = mock(RevokedAccessTokenRepository.class);
        userRepository = mock(UserRepository.class);
        service = new TokenRevocationService(revokedTokenRepository, userRepository, FIXED_CLOCK);
    }

    @Test
    void revokesTokenIdempotentlyAndIgnoresBlankJti() {
        UUID userId = UUID.randomUUID();
        Instant expiresAt = FIXED_NOW.plusSeconds(3600);

        service.revokeToken(userId, "  ", expiresAt);
        verify(revokedTokenRepository, never()).insertIfAbsent(any(), any(), any(), any());

        service.revokeToken(userId, "jti-1", expiresAt);
        verify(revokedTokenRepository).insertIfAbsent("jti-1", userId, expiresAt, FIXED_NOW);
    }

    @Test
    void incrementsTokenVersionOnLogoutAllAndRejectsInactiveUser() {
        User active =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        when(userRepository.findById(active.getId())).thenReturn(Optional.of(active));

        service.revokeAllForUser(active.getId());
        assertThat(active.getTokenVersion()).isEqualTo(1L);
        assertThat(active.getUpdatedAt()).isEqualTo(FIXED_NOW);
        verify(userRepository).saveAndFlush(active);

        active.deactivate(FIXED_NOW);
        assertThatThrownBy(() -> service.revokeAllForUser(active.getId()))
                .isInstanceOf(UnauthorizedException.class);
    }
}

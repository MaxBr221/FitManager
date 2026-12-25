package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@Tag("unit")
class AdminUserServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-22T00:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private UserRepository userRepository;
    private AdministrativeAuditService auditService;
    private AdminUserService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        auditService = mock(AdministrativeAuditService.class);
        service = new AdminUserService(userRepository, auditService, FIXED_CLOCK);
    }

    @Test
    void enforcesPlatformAdminAndValidatesPaginationIncludingOffsetOverflow() {
        assertThatThrownBy(() -> service.list(false, null, 0, 20))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getById(false, UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.deactivate(false, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reactivate(false, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(userRepository);

        assertThatThrownBy(() -> service.list(true, null, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(true, null, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(true, null, 0, 101))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(true, null, Integer.MAX_VALUE, 20))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void listsUsersWithOptionalStatusFilterGetsByIdAndRedactsToString() {
        User active =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        when(userRepository.findAllOrdered(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(active)));
        when(userRepository.findAllByStatusOrdered(any(UserStatus.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(active)));
        when(userRepository.findById(active.getId())).thenReturn(Optional.of(active));

        AdminUserPageResponse all = service.list(true, null, 0, 20);
        assertThat(all.items()).hasSize(1);
        assertThat(all.items().get(0).email()).isEqualTo("ana@fit.com");
        assertThat(all.items().get(0).toString())
                .doesNotContain("ana@fit.com")
                .doesNotContain("Ana");

        AdminUserPageResponse filtered = service.list(true, UserStatus.ACTIVE, 0, 20);
        assertThat(filtered.totalElements()).isEqualTo(1);

        assertThat(service.getById(true, active.getId()).id()).isEqualTo(active.getId());
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());
        when(userRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById(true, missingId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deactivate(true, UUID.randomUUID(), missingId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.reactivate(true, UUID.randomUUID(), missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deactivatesAndReactivatesUserIdempotentlyWhileBlockingSelfAndPending() {
        UUID adminId = UUID.fromString("00000000-0000-4000-8000-000000000099");
        User target =
                User.createActive(
                        "Bruno", "bruno@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        when(userRepository.findByIdForUpdate(target.getId())).thenReturn(Optional.of(target));
        when(userRepository.saveAndFlush(target)).thenReturn(target);

        assertThatThrownBy(() -> service.deactivate(true, adminId, adminId))
                .isInstanceOf(BusinessRuleException.class);

        User pending = User.createPendingActivation("Clara", "clara@fit.com", false, FIXED_NOW);
        when(userRepository.findByIdForUpdate(pending.getId())).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> service.deactivate(true, adminId, pending.getId()))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.reactivate(true, adminId, pending.getId()))
                .isInstanceOf(BusinessRuleException.class);

        AdminUserResponse deactivated = service.deactivate(true, adminId, target.getId());
        assertThat(deactivated.status()).isEqualTo(UserStatus.INACTIVE);
        assertThat(deactivated.updatedAt()).isEqualTo(FIXED_NOW);
        verify(auditService)
                .recordUserAccountAction(
                        adminId, target.getId(), AdministrativeAction.USER_DEACTIVATED);

        // Idempotente: já INACTIVE não sobrescreve updatedAt nem persiste/audita de novo
        Instant later = FIXED_NOW.plusSeconds(60);
        AdminUserService laterService =
                new AdminUserService(
                        userRepository, auditService, Clock.fixed(later, ZoneOffset.UTC));
        AdminUserResponse deactivatedAgain =
                laterService.deactivate(true, adminId, target.getId());
        assertThat(deactivatedAgain.status()).isEqualTo(UserStatus.INACTIVE);
        assertThat(deactivatedAgain.updatedAt()).isEqualTo(FIXED_NOW);
        verify(userRepository, times(1)).saveAndFlush(target);

        AdminUserResponse reactivated = laterService.reactivate(true, adminId, target.getId());
        assertThat(reactivated.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(reactivated.updatedAt()).isEqualTo(later);
        verify(auditService)
                .recordUserAccountAction(
                        adminId, target.getId(), AdministrativeAction.USER_REACTIVATED);

        // Idempotente: já ACTIVE não sobrescreve updatedAt nem persiste/audita de novo
        AdminUserService evenLater =
                new AdminUserService(
                        userRepository,
                        auditService,
                        Clock.fixed(later.plusSeconds(60), ZoneOffset.UTC));
        AdminUserResponse reactivatedAgain = evenLater.reactivate(true, adminId, target.getId());
        assertThat(reactivatedAgain.updatedAt()).isEqualTo(later);
        verify(userRepository, times(2)).saveAndFlush(target);
        verify(auditService, times(1))
                .recordUserAccountAction(
                        adminId, target.getId(), AdministrativeAction.USER_DEACTIVATED);
        verify(auditService, times(1))
                .recordUserAccountAction(
                        adminId, target.getId(), AdministrativeAction.USER_REACTIVATED);
    }
}

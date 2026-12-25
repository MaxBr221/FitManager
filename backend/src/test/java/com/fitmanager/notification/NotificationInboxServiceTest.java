package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@Tag("unit")
class NotificationInboxServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T16:00:00Z");

    @Test
    void listsCountsMarksSingleAndAllAsReadAndValidatesBounds() {
        NotificationRepository repository = mock(NotificationRepository.class);
        NotificationInboxService service =
                new NotificationInboxService(repository, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
        UUID academyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AcademyScope scope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        Notification notification =
                Notification.create(
                        academyId,
                        userId,
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        "WORKOUT_PLAN",
                        UUID.randomUUID(),
                        "Nova ficha",
                        "Liberada.",
                        FIXED_NOW.minusSeconds(60));

        when(repository.findByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                        academyId, userId, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(notification), PageRequest.of(0, 20), 1));
        when(repository.findByAcademyIdAndRecipientUserIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(
                        academyId, userId, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(notification), PageRequest.of(0, 10), 1));
        when(repository.countByAcademyIdAndRecipientUserIdAndReadAtIsNull(academyId, userId))
                .thenReturn(1L);
        when(repository.findByIdAndAcademyIdAndRecipientUserId(
                        notification.getId(), academyId, userId))
                .thenReturn(Optional.of(notification));
        when(repository.saveAndFlush(any(Notification.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        NotificationPageResponse all = service.list(scope, userId, false, null, null);
        assertThat(all.totalElements()).isEqualTo(1);
        assertThat(all.items().getFirst().toString())
                .doesNotContain("Nova ficha")
                .doesNotContain("Liberada.");

        assertThat(service.list(scope, userId, true, 0, 10).totalElements()).isEqualTo(1);
        assertThat(service.countUnread(scope, userId).unreadCount()).isEqualTo(1L);

        NotificationResponse read = service.markAsRead(scope, userId, notification.getId());
        assertThat(read.readAt()).isEqualTo(FIXED_NOW);

        // Idempotência: segunda chamada com relógio posterior preserva o readAt original
        NotificationInboxService laterService =
                new NotificationInboxService(
                        repository, Clock.fixed(FIXED_NOW.plusSeconds(300), ZoneOffset.UTC));
        NotificationResponse readAgain =
                laterService.markAsRead(scope, userId, notification.getId());
        assertThat(readAgain.readAt()).isEqualTo(FIXED_NOW);

        service.markAllAsRead(scope, userId);
        verify(repository).markAllAsRead(academyId, userId, FIXED_NOW);

        // Guardas de erro
        assertThatThrownBy(() -> service.list(null, userId, false, 0, 20))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(scope, userId, false, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(scope, userId, false, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(scope, userId, false, 0, 101))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(scope, userId, false, Integer.MAX_VALUE, 2))
                .isInstanceOf(BadRequestException.class);

        UUID missingId = UUID.randomUUID();
        when(repository.findByIdAndAcademyIdAndRecipientUserId(missingId, academyId, userId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.markAsRead(scope, userId, missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

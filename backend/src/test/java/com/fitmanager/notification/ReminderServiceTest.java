package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ReminderServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T14:00:00Z");

    @Test
    void managesReminderLifecycleEnforcesCapValidatesTimezoneAndMasksToString() {
        ReminderRepository repository = mock(ReminderRepository.class);
        ReminderService service =
                new ReminderService(repository, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
        UUID academyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AcademyScope scope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        when(repository.countByAcademyIdAndUserId(academyId, userId)).thenReturn(0L);
        when(repository.saveAndFlush(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        SaveReminderRequest req =
                new SaveReminderRequest(
                        "Treino de pernas",
                        "Não esqueça seu treino hoje!",
                        Set.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
                        LocalTime.of(18, 0),
                        null,
                        true);
        ReminderResponse created = service.create(scope, userId, req);
        assertThat(created.timezone()).isEqualTo(Reminder.DEFAULT_TIMEZONE);
        assertThat(created.enabled()).isTrue();
        assertThat(created.sendEmail()).isTrue();
        assertThat(created.nextTriggerAt()).isNotNull();
        assertThat(created.toString())
                .doesNotContain("Treino de pernas")
                .doesNotContain("Não esqueça");

        Reminder entity =
                Reminder.create(
                        academyId,
                        userId,
                        "Treino A",
                        "Msg A",
                        Set.of(DayOfWeek.TUESDAY),
                        LocalTime.of(7, 0),
                        java.time.ZoneId.of("America/Sao_Paulo"),
                        false,
                        FIXED_NOW);
        when(repository.findByIdAndAcademyIdAndUserId(entity.getId(), academyId, userId))
                .thenReturn(Optional.of(entity));
        when(repository.findAllByAcademyIdAndUserIdOrderByCreatedAtDescIdDesc(academyId, userId))
                .thenReturn(List.of(entity));

        assertThat(service.list(scope, userId)).hasSize(1);

        ReminderResponse paused = service.toggle(scope, userId, entity.getId(), false);
        assertThat(paused.enabled()).isFalse();
        assertThat(paused.nextTriggerAt()).isNull();

        ReminderResponse resumed = service.toggle(scope, userId, entity.getId(), true);
        assertThat(resumed.enabled()).isTrue();
        assertThat(resumed.nextTriggerAt()).isNotNull();

        ReminderResponse updated =
                service.update(
                        scope,
                        userId,
                        entity.getId(),
                        new SaveReminderRequest(
                                "Treino B",
                                "Msg B",
                                Set.of(DayOfWeek.FRIDAY),
                                LocalTime.of(9, 15),
                                "UTC",
                                true));
        assertThat(updated.timezone()).isEqualTo("UTC");
        assertThat(updated.title()).isEqualTo("Treino B");

        service.delete(scope, userId, entity.getId());
        verify(repository).delete(entity);

        // Limite de lembretes + lock transacional contra TOCTOU
        verify(repository).acquireUserScopeLock(academyId + ":" + userId);
        when(repository.countByAcademyIdAndUserId(academyId, userId))
                .thenReturn((long) ReminderService.MAX_REMINDERS_PER_USER_PER_ACADEMY);
        assertThatThrownBy(() -> service.create(scope, userId, req))
                .isInstanceOf(BusinessRuleException.class);

        // Fuso inválido (região desconhecida ou offset fixo não-IANA) e escopo ausente
        when(repository.countByAcademyIdAndUserId(academyId, userId)).thenReturn(0L);
        assertThatThrownBy(
                        () ->
                                service.create(
                                        scope,
                                        userId,
                                        new SaveReminderRequest(
                                                "T",
                                                "M",
                                                Set.of(DayOfWeek.MONDAY),
                                                LocalTime.of(8, 0),
                                                "Invalid/Zone",
                                                false)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                service.create(
                                        scope,
                                        userId,
                                        new SaveReminderRequest(
                                                "T",
                                                "M",
                                                Set.of(DayOfWeek.MONDAY),
                                                LocalTime.of(8, 0),
                                                "+03:00",
                                                null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(null, userId))
                .isInstanceOf(ForbiddenException.class);

        UUID missingId = UUID.randomUUID();
        when(repository.findByIdAndAcademyIdAndUserId(missingId, academyId, userId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(scope, userId, missingId, req))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.toggle(scope, userId, missingId, true))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(scope, userId, missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

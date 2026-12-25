package com.fitmanager.notification;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestão de lembretes semanais configuráveis no escopo do membro autenticado e da academia
 * (NOT-04, ADR-0001).
 */
@Service
@Transactional
public class ReminderService {

    public static final int MAX_REMINDERS_PER_USER_PER_ACADEMY = 20;
    static final String REMINDER_NOT_FOUND_MESSAGE = "Lembrete não encontrado.";

    private final ReminderRepository reminderRepository;
    private final Clock clock;

    public ReminderService(ReminderRepository reminderRepository, Clock clock) {
        this.reminderRepository =
                Objects.requireNonNull(reminderRepository, "reminderRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> list(AcademyScope scope, UUID actorUserId) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        return reminderRepository
                .findAllByAcademyIdAndUserIdOrderByCreatedAtDescIdDesc(
                        scope.academyId(), actorUserId)
                .stream()
                .map(ReminderResponse::from)
                .toList();
    }

    public ReminderResponse create(
            AcademyScope scope, UUID actorUserId, SaveReminderRequest request) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(request, "request não pode ser nulo.");

        reminderRepository.acquireUserScopeLock(scope.academyId() + ":" + actorUserId);
        long existing =
                reminderRepository.countByAcademyIdAndUserId(scope.academyId(), actorUserId);
        if (existing >= MAX_REMINDERS_PER_USER_PER_ACADEMY) {
            throw new BusinessRuleException(
                    "Limite máximo de "
                            + MAX_REMINDERS_PER_USER_PER_ACADEMY
                            + " lembretes atingido para esta academia.");
        }

        ZoneId zoneId = resolveZoneId(request.timezone());
        Reminder reminder =
                Reminder.create(
                        scope.academyId(),
                        actorUserId,
                        request.title(),
                        request.message(),
                        request.daysOfWeek(),
                        request.timeOfDay(),
                        zoneId,
                        Boolean.TRUE.equals(request.sendEmail()),
                        clock.instant());
        return ReminderResponse.from(reminderRepository.saveAndFlush(reminder));
    }

    public ReminderResponse update(
            AcademyScope scope,
            UUID actorUserId,
            UUID reminderId,
            SaveReminderRequest request) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(reminderId, "reminderId não pode ser nulo.");
        Objects.requireNonNull(request, "request não pode ser nulo.");

        Reminder reminder = findOwnedReminder(scope.academyId(), actorUserId, reminderId);
        ZoneId zoneId = resolveZoneId(request.timezone());
        reminder.update(
                request.title(),
                request.message(),
                request.daysOfWeek(),
                request.timeOfDay(),
                zoneId,
                Boolean.TRUE.equals(request.sendEmail()),
                clock.instant());
        return ReminderResponse.from(reminderRepository.saveAndFlush(reminder));
    }

    public ReminderResponse toggle(
            AcademyScope scope, UUID actorUserId, UUID reminderId, boolean enabled) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(reminderId, "reminderId não pode ser nulo.");

        Reminder reminder = findOwnedReminder(scope.academyId(), actorUserId, reminderId);
        reminder.setEnabled(enabled, clock.instant());
        return ReminderResponse.from(reminderRepository.saveAndFlush(reminder));
    }

    public void delete(AcademyScope scope, UUID actorUserId, UUID reminderId) {
        requireMemberScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(reminderId, "reminderId não pode ser nulo.");

        Reminder reminder = findOwnedReminder(scope.academyId(), actorUserId, reminderId);
        reminderRepository.delete(reminder);
        reminderRepository.flush();
    }

    private Reminder findOwnedReminder(UUID academyId, UUID actorUserId, UUID reminderId) {
        return reminderRepository
                .findByIdAndAcademyIdAndUserId(reminderId, academyId, actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException(REMINDER_NOT_FOUND_MESSAGE));
    }

    private static ZoneId resolveZoneId(String rawTimezone) {
        String value =
                rawTimezone == null || rawTimezone.isBlank()
                        ? Reminder.DEFAULT_TIMEZONE
                        : rawTimezone.strip();
        if (value.length() > Reminder.MAX_TIMEZONE_LENGTH
                || !ZoneId.getAvailableZoneIds().contains(value)) {
            throw new BadRequestException("Fuso horário IANA inválido.");
        }
        try {
            return ZoneId.of(value);
        } catch (DateTimeException ex) {
            throw new BadRequestException("Fuso horário IANA inválido.");
        }
    }

    private static void requireMemberScope(AcademyScope scope) {
        if (scope == null || scope.academyId() == null) {
            throw new ForbiddenException(
                    "Apenas membros ativos da academia podem gerenciar seus lembretes.");
        }
    }
}

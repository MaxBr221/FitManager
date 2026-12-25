package com.fitmanager.notification;

import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Lembrete semanal configurável por membro e academia (NOT-04, ADR-0001).
 *
 * <p>{@code toString()} omite título, mensagem e {@code userId} ({@code SEG-06}).
 */
@Entity
@Table(name = "reminders")
public class Reminder {

    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MAX_MESSAGE_LENGTH = 280;
    public static final int MAX_TIMEZONE_LENGTH = 64;
    public static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "title", nullable = false, length = MAX_TITLE_LENGTH)
    private String title;

    @Column(name = "message", nullable = false, length = MAX_MESSAGE_LENGTH)
    private String message;

    @Column(name = "days_of_week_mask", nullable = false)
    private short daysOfWeekMask;

    @Column(name = "time_of_day", nullable = false)
    private LocalTime timeOfDay;

    @Column(name = "timezone", nullable = false, length = MAX_TIMEZONE_LENGTH)
    private String timezone;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "send_email", nullable = false)
    private boolean sendEmail;

    @Column(name = "next_trigger_at")
    private Instant nextTriggerAt;

    @Column(name = "last_triggered_at")
    private Instant lastTriggeredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Reminder() {}

    private Reminder(
            UUID id,
            UUID academyId,
            UUID userId,
            String title,
            String message,
            short daysOfWeekMask,
            LocalTime timeOfDay,
            String timezone,
            boolean sendEmail,
            Instant nextTriggerAt,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.userId = userId;
        this.title = title;
        this.message = message;
        this.daysOfWeekMask = daysOfWeekMask;
        this.timeOfDay = timeOfDay;
        this.timezone = timezone;
        this.enabled = true;
        this.sendEmail = sendEmail;
        this.nextTriggerAt = nextTriggerAt;
        this.lastTriggeredAt = null;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Reminder create(
            UUID academyId,
            UUID userId,
            String title,
            String message,
            Collection<DayOfWeek> daysOfWeek,
            LocalTime timeOfDay,
            ZoneId zoneId,
            boolean sendEmail,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(timeOfDay, "timeOfDay não pode ser nulo.");
        Objects.requireNonNull(zoneId, "zoneId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        String normalizedTitle = validateTitle(title);
        String normalizedMessage = validateMessage(message);
        short mask = ReminderScheduleCalculator.toMask(daysOfWeek);
        LocalTime normalizedTime = timeOfDay.truncatedTo(ChronoUnit.MINUTES);
        Instant safeNow = now.truncatedTo(ChronoUnit.MICROS);
        Instant nextTrigger =
                ReminderScheduleCalculator.nextTriggerAfter(mask, normalizedTime, zoneId, safeNow);

        return new Reminder(
                UUID.randomUUID(),
                academyId,
                userId,
                normalizedTitle,
                normalizedMessage,
                mask,
                normalizedTime,
                zoneId.getId(),
                sendEmail,
                nextTrigger,
                safeNow);
    }

    public void update(
            String title,
            String message,
            Collection<DayOfWeek> daysOfWeek,
            LocalTime timeOfDay,
            ZoneId zoneId,
            boolean sendEmail,
            Instant now) {
        Objects.requireNonNull(timeOfDay, "timeOfDay não pode ser nulo.");
        Objects.requireNonNull(zoneId, "zoneId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        String normalizedTitle = validateTitle(title);
        String normalizedMessage = validateMessage(message);
        short mask = ReminderScheduleCalculator.toMask(daysOfWeek);
        LocalTime normalizedTime = timeOfDay.truncatedTo(ChronoUnit.MINUTES);
        Instant safeNow = clampUpdatedAt(now.truncatedTo(ChronoUnit.MICROS));

        this.title = normalizedTitle;
        this.message = normalizedMessage;
        this.daysOfWeekMask = mask;
        this.timeOfDay = normalizedTime;
        this.timezone = zoneId.getId();
        this.sendEmail = sendEmail;
        this.nextTriggerAt =
                this.enabled
                        ? ReminderScheduleCalculator.nextTriggerAfter(
                                mask, normalizedTime, zoneId, safeNow)
                        : null;
        this.updatedAt = safeNow;
    }

    public void setEnabled(boolean enabled, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        Instant safeNow = clampUpdatedAt(now.truncatedTo(ChronoUnit.MICROS));
        this.enabled = enabled;
        this.nextTriggerAt =
                enabled
                        ? ReminderScheduleCalculator.nextTriggerAfter(
                                this.daysOfWeekMask,
                                this.timeOfDay,
                                ZoneId.of(this.timezone),
                                safeNow)
                        : null;
        this.updatedAt = safeNow;
    }

    public void advanceAfterTrigger(Instant triggeredAt) {
        Objects.requireNonNull(triggeredAt, "triggeredAt não pode ser nulo.");
        Instant safeNow = clampUpdatedAt(triggeredAt.truncatedTo(ChronoUnit.MICROS));
        this.lastTriggeredAt = safeNow;
        if (this.enabled) {
            this.nextTriggerAt =
                    ReminderScheduleCalculator.nextTriggerAfter(
                            this.daysOfWeekMask,
                            this.timeOfDay,
                            ZoneId.of(this.timezone),
                            safeNow);
        } else {
            this.nextTriggerAt = null;
        }
        this.updatedAt = safeNow;
    }

    public List<DayOfWeek> getDaysOfWeek() {
        return ReminderScheduleCalculator.fromMask(this.daysOfWeekMask);
    }

    private Instant clampUpdatedAt(Instant now) {
        return now.isBefore(this.createdAt) ? this.createdAt : now;
    }

    private static String validateTitle(String title) {
        return DomainValidation.requireSingleLineText(
                title,
                MAX_TITLE_LENGTH,
                "Título do lembrete é obrigatório.",
                "Título do lembrete deve ter no máximo " + MAX_TITLE_LENGTH + " caracteres.",
                "Título do lembrete não deve conter quebras de linha ou caracteres de controle.");
    }

    private static String validateMessage(String message) {
        return DomainValidation.requireSingleLineText(
                message,
                MAX_MESSAGE_LENGTH,
                "Mensagem do lembrete é obrigatória.",
                "Mensagem do lembrete deve ter no máximo " + MAX_MESSAGE_LENGTH + " caracteres.",
                "Mensagem do lembrete não deve conter quebras de linha ou caracteres de controle.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public short getDaysOfWeekMask() {
        return daysOfWeekMask;
    }

    public LocalTime getTimeOfDay() {
        return timeOfDay;
    }

    public String getTimezone() {
        return timezone;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isSendEmail() {
        return sendEmail;
    }

    public Instant getNextTriggerAt() {
        return nextTriggerAt;
    }

    public Instant getLastTriggeredAt() {
        return lastTriggeredAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Reminder other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Reminder[id="
                + id
                + ", academyId="
                + academyId
                + ", enabled="
                + enabled
                + ", sendEmail="
                + sendEmail
                + "]";
    }
}

package com.fitmanager.notification;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Representação pública de um lembrete do usuário autenticado (NOT-04, SEG-06). Omite {@code
 * academyId} e {@code userId}, além de mascarar título e mensagem em {@code toString()}.
 */
public record ReminderResponse(
        UUID id,
        String title,
        String message,
        List<DayOfWeek> daysOfWeek,
        @JsonFormat(pattern = "HH:mm") LocalTime timeOfDay,
        String timezone,
        boolean enabled,
        boolean sendEmail,
        Instant nextTriggerAt,
        Instant lastTriggeredAt,
        Instant createdAt,
        Instant updatedAt) {

    static ReminderResponse from(Reminder reminder) {
        return new ReminderResponse(
                reminder.getId(),
                reminder.getTitle(),
                reminder.getMessage(),
                reminder.getDaysOfWeek(),
                reminder.getTimeOfDay(),
                reminder.getTimezone(),
                reminder.isEnabled(),
                reminder.isSendEmail(),
                reminder.getNextTriggerAt(),
                reminder.getLastTriggeredAt(),
                reminder.getCreatedAt(),
                reminder.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "ReminderResponse[id="
                + id
                + ", enabled="
                + enabled
                + ", sendEmail="
                + sendEmail
                + "]";
    }
}

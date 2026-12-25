package com.fitmanager.notification;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

/** Payload de criação ou atualização de lembrete semanal configurável (NOT-04). */
public record SaveReminderRequest(
        @NotBlank(message = "Título do lembrete é obrigatório.")
                @Size(
                        max = Reminder.MAX_TITLE_LENGTH,
                        message =
                                "Título do lembrete deve ter no máximo "
                                        + Reminder.MAX_TITLE_LENGTH
                                        + " caracteres.")
                String title,
        @NotBlank(message = "Mensagem do lembrete é obrigatória.")
                @Size(
                        max = Reminder.MAX_MESSAGE_LENGTH,
                        message =
                                "Mensagem do lembrete deve ter no máximo "
                                        + Reminder.MAX_MESSAGE_LENGTH
                                        + " caracteres.")
                String message,
        @NotEmpty(message = "Selecione ao menos um dia da semana.") Set<DayOfWeek> daysOfWeek,
        @NotNull(message = "Horário do lembrete é obrigatório.")
                @JsonFormat(pattern = "HH:mm")
                LocalTime timeOfDay,
        @Size(
                        max = Reminder.MAX_TIMEZONE_LENGTH,
                        message =
                                "Fuso horário deve ter no máximo "
                                        + Reminder.MAX_TIMEZONE_LENGTH
                                        + " caracteres.")
                String timezone,
        Boolean sendEmail) {

    @Override
    public String toString() {
        return "SaveReminderRequest[daysCount="
                + (daysOfWeek == null ? 0 : daysOfWeek.size())
                + ", timeOfDay="
                + timeOfDay
                + ", sendEmail="
                + Boolean.TRUE.equals(sendEmail)
                + "]";
    }
}

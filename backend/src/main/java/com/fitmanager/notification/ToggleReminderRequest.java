package com.fitmanager.notification;

import jakarta.validation.constraints.NotNull;

/** Payload para ativar ou pausar um lembrete configurável (NOT-04). */
public record ToggleReminderRequest(@NotNull(message = "Campo enabled é obrigatório.") Boolean enabled) {}

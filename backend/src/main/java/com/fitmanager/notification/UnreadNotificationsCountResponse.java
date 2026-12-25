package com.fitmanager.notification;

/** Contagem de notificações internas ainda não lidas pelo usuário autenticado na academia. */
public record UnreadNotificationsCountResponse(long unreadCount) {}

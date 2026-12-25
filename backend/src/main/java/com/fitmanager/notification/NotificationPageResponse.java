package com.fitmanager.notification;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada da caixa de entrada de notificações internas (NOT-02). */
public record NotificationPageResponse(
        List<NotificationResponse> items, int page, int size, long totalElements, int totalPages) {

    public NotificationPageResponse {
        Objects.requireNonNull(items, "items não pode ser nulo.");
        items = List.copyOf(items);
    }

    public static NotificationPageResponse from(Page<NotificationResponse> pageResult) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new NotificationPageResponse(
                pageResult.getContent(),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}

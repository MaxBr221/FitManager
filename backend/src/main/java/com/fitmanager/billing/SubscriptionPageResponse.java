package com.fitmanager.billing;

import java.util.List;
import org.springframework.data.domain.Page;

/** Página de assinaturas SaaS ordenada da mais recente para a mais antiga. */
public record SubscriptionPageResponse(
        List<SubscriptionResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public SubscriptionPageResponse {
        items = List.copyOf(items);
    }

    public static SubscriptionPageResponse from(Page<Subscription> pageResult) {
        return new SubscriptionPageResponse(
                pageResult.getContent().stream().map(SubscriptionResponse::from).toList(),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}

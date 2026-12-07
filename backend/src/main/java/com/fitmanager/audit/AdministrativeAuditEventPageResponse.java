package com.fitmanager.audit;

import java.util.List;

/** Página de registros administrativos ordenada do mais recente para o mais antigo. */
public record AdministrativeAuditEventPageResponse(
        List<AdministrativeAuditEventResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public AdministrativeAuditEventPageResponse {
        items = List.copyOf(items);
    }
}

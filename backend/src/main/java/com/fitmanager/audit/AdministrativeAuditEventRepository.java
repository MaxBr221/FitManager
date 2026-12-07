package com.fitmanager.audit;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistência append-only dos registros de ações administrativas. */
public interface AdministrativeAuditEventRepository
        extends JpaRepository<AdministrativeAuditEvent, UUID> {

    Page<AdministrativeAuditEvent> findByAcademyId(UUID academyId, Pageable pageable);
}

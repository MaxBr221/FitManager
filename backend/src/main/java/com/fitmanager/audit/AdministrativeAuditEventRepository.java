package com.fitmanager.audit;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Persistência append-only dos registros de ações administrativas e de segurança. */
public interface AdministrativeAuditEventRepository
        extends JpaRepository<AdministrativeAuditEvent, UUID>,
                JpaSpecificationExecutor<AdministrativeAuditEvent> {

    Page<AdministrativeAuditEvent> findByAcademyId(UUID academyId, Pageable pageable);
}

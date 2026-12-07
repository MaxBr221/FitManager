package com.fitmanager.academy;

import com.fitmanager.audit.AdministrativeAuditEventPageResponse;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta paginada do registro de ações administrativas de uma academia, restrita ao
 * Administrador da Plataforma (ACA-06), inclusive para academias desativadas.
 */
@Service
@Transactional(readOnly = true)
public class AcademyAuditQueryService {

    private final AcademyRepository academyRepository;
    private final AdministrativeAuditService auditService;

    public AcademyAuditQueryService(
            AcademyRepository academyRepository, AdministrativeAuditService auditService) {
        this.academyRepository = academyRepository;
        this.auditService = auditService;
    }

    public AdministrativeAuditEventPageResponse listByPlatformAdmin(
            boolean platformAdmin, UUID academyId, int page, int size) {
        if (!platformAdmin) {
            throw new ForbiddenException(
                    "Apenas administrador da plataforma pode consultar o registro de ações"
                            + " administrativas.");
        }
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        if (!academyRepository.existsById(academyId)) {
            throw new ResourceNotFoundException("Academia não encontrada.");
        }
        return auditService.listByAcademy(academyId, page, size);
    }
}

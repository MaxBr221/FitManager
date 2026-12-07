package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.audit.AdministrativeAuditEventPageResponse;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AcademyAuditQueryServiceTest {

    private final AcademyRepository academyRepository = mock(AcademyRepository.class);
    private final AdministrativeAuditService auditService = mock(AdministrativeAuditService.class);
    private final AcademyAuditQueryService service =
            new AcademyAuditQueryService(academyRepository, auditService);

    @Test
    void listsEventsForExistingAcademyIncludingDeactivatedOne() {
        Academy academy =
                Academy.create("Academia Antiga", null, null, null, Instant.parse("2026-01-01T00:00:00Z"));
        academy.deactivate(Instant.parse("2026-06-01T00:00:00Z"));
        AdministrativeAuditEventPageResponse page =
                new AdministrativeAuditEventPageResponse(List.of(), 1, 10, 10, 1);
        when(academyRepository.existsById(academy.getId())).thenReturn(true);
        when(auditService.listByAcademy(academy.getId(), 1, 10)).thenReturn(page);

        assertThat(service.listByPlatformAdmin(true, academy.getId(), 1, 10)).isSameAs(page);
    }

    @Test
    void rejectsNonAdminBeforeTouchingRepositoriesAndMissingAcademyWithNotFound() {
        UUID academyId = UUID.randomUUID();

        assertThatThrownBy(() -> service.listByPlatformAdmin(false, academyId, 0, 20))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage(
                        "Apenas administrador da plataforma pode consultar o registro de ações"
                                + " administrativas.");
        verifyNoInteractions(academyRepository, auditService);

        when(academyRepository.existsById(academyId)).thenReturn(false);
        assertThatThrownBy(() -> service.listByPlatformAdmin(true, academyId, 0, 20))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Academia não encontrada.");
        verifyNoInteractions(auditService);
    }
}

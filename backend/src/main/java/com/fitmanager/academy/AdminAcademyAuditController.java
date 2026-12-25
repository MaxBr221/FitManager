package com.fitmanager.academy;

import com.fitmanager.audit.AdministrativeAuditEventPageResponse;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequirePlatformAdmin;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consulta do registro de ações administrativas de uma academia (ACA-06). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Registro de Ações Administrativas",
        description =
                "Consulta paginada das ações administrativas e de ciclo de vida de fichas"
                        + " registradas para uma academia pelo Administrador da Plataforma (sem"
                        + " eventos globais de USER).")
public class AdminAcademyAuditController {

    private final AcademyAuditQueryService academyAuditQueryService;

    public AdminAcademyAuditController(AcademyAuditQueryService academyAuditQueryService) {
        this.academyAuditQueryService = academyAuditQueryService;
    }

    @GetMapping("/api/v1/admin/academies/{academyId}/audit-events")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Listar ações administrativas registradas de uma academia (mais recentes"
                            + " primeiro)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de registros retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador da academia ou parâmetros de paginação inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Academia não encontrada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AdministrativeAuditEventPageResponse list(
            @PathVariable UUID academyId,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "0")
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(description = "Itens por página (1 a 100).")
                    @RequestParam(defaultValue = "20")
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = AdministrativeAuditService.MAX_PAGE_SIZE,
                            message =
                                    "O tamanho da página deve ser no máximo "
                                            + AdministrativeAuditService.MAX_PAGE_SIZE
                                            + ".")
                    int size,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return academyAuditQueryService.listByPlatformAdmin(
                principal.isPlatformAdmin(), academyId, page, size);
    }
}

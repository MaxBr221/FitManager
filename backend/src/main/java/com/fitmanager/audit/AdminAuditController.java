package com.fitmanager.audit;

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
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consulta global paginada e filtrável de eventos de auditoria sem PII (SEG-10). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração — Auditoria de Ações",
        description =
                "Consulta global filtrável de eventos de auditoria de academias, vínculos,"
                        + " fichas de treino e contas de usuário (sem dados pessoais).")
public class AdminAuditController {

    private final AdministrativeAuditService auditService;

    public AdminAuditController(AdministrativeAuditService auditService) {
        this.auditService =
                Objects.requireNonNull(auditService, "auditService não pode ser nulo.");
    }

    @GetMapping("/api/v1/admin/audit-events")
    @Operation(
            summary = "Listar eventos de auditoria da plataforma (mais recentes primeiro)",
            description =
                    "Permite filtrar por academyId, targetType e action, retornando apenas"
                            + " identificadores, origem, enums e timestamps (sem PII nem conteúdo"
                            + " de fichas).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de eventos retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Filtros ou parâmetros de paginação inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AdministrativeAuditEventPageResponse list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(description = "Filtra por UUID da academia.")
                    @RequestParam(required = false)
                    UUID academyId,
            @Parameter(description = "Filtra por tipo do recurso auditado.")
                    @RequestParam(required = false)
                    AuditTargetType targetType,
            @Parameter(description = "Filtra pela ação auditada.")
                    @RequestParam(required = false)
                    AdministrativeAction action,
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
                    int size) {
        SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return auditService.search(academyId, targetType, action, page, size);
    }
}
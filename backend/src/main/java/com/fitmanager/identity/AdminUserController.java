package com.fitmanager.identity;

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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints administrativos globais para consulta, desativação e reativação de contas (AUT-09). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@RequestMapping("/api/v1/admin/users")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração — Contas de Usuário",
        description = "Consulta e ativação/desativação global de contas de acesso (AUT-09).")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService =
                Objects.requireNonNull(adminUserService, "adminUserService não pode ser nulo.");
    }

    @GetMapping
    @Operation(summary = "Listar contas de usuário da plataforma de forma paginada")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de contas retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Filtro de status ou paginação inválidos.",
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
    public AdminUserPageResponse list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(description = "Filtra pelo estado global da conta.")
                    @RequestParam(required = false)
                    UserStatus status,
            @RequestParam(defaultValue = "" + AdminUserService.DEFAULT_PAGE)
                    @Min(value = 0, message = "Página deve ser maior ou igual a 0.")
                    int page,
            @RequestParam(defaultValue = "" + AdminUserService.DEFAULT_SIZE)
                    @Min(value = 1, message = "Tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = AdminUserService.MAX_SIZE,
                            message =
                                    "Tamanho da página deve ser no máximo "
                                            + AdminUserService.MAX_SIZE
                                            + ".")
                    int size) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return adminUserService.list(principal.isPlatformAdmin(), status, page, size);
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Consultar detalhes seguros de uma conta de usuário")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conta encontrada."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador de usuário inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Usuário não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AdminUserResponse getById(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID userId) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return adminUserService.getById(principal.isPlatformAdmin(), userId);
    }

    @PatchMapping("/{userId}/deactivate")
    @Operation(
            summary = "Desativar conta global de usuário preservando histórico",
            description =
                    "Bloqueia imediatamente novos logins e JWTs já emitidos em todas as academias"
                            + " sem excluir vínculos nem histórico.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conta desativada (idempotente)."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador de usuário inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Usuário não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Autodesativação da própria conta ou desativação de conta"
                                + " PENDING_ACTIVATION não são permitidas.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AdminUserResponse deactivate(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID userId) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return adminUserService.deactivate(
                principal.isPlatformAdmin(), principal.getUserId(), userId);
    }

    @PatchMapping("/{userId}/reactivate")
    @Operation(
            summary = "Reativar conta global de usuário previamente desativada",
            description =
                    "Restaura o acesso conforme os vínculos ativos existentes. Contas"
                            + " PENDING_ACTIVATION exigem ativação por convite.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conta reativada (idempotente)."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador de usuário inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Usuário não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Conta pendente de ativação não pode ser reativada sem senha.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AdminUserResponse reactivate(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID userId) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return adminUserService.reactivate(
                principal.isPlatformAdmin(), principal.getUserId(), userId);
    }
}

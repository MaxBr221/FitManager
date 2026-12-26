package com.fitmanager.academy;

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
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Gestão global de planos SaaS e limites operacionais reservada ao Administrador da Plataforma. */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@RequestMapping("/api/v1/admin/plans")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração — Planos e Limites",
        description = "Cadastro, edição e ciclo de vida dos planos comerciais SaaS (SAAS-05).")
public class AdminPlanController {

    private final PlanService planService;

    public AdminPlanController(PlanService planService) {
        this.planService = planService;
    }

    @PostMapping
    @Operation(summary = "Cadastrar novo plano SaaS global")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Plano cadastrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do plano inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Código de plano já existente.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Regra de domínio violada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PlanResponse> create(
            @Valid @RequestBody SavePlanRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        PlanResponse created = planService.create(actorId(authenticatedUser), request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{planId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Listar planos SaaS globais")
    public List<PlanResponse> list(@RequestParam(required = false) Boolean active) {
        return planService.list(active);
    }

    @GetMapping("/{planId}")
    @Operation(summary = "Consultar plano SaaS por identificador")
    public PlanResponse getById(@PathVariable UUID planId) {
        return planService.getById(planId);
    }

    @PutMapping("/{planId}")
    @Operation(summary = "Atualizar dados e limites de um plano SaaS")
    public PlanResponse update(
            @PathVariable UUID planId,
            @Valid @RequestBody SavePlanRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return planService.update(actorId(authenticatedUser), planId, request.toCommand());
    }

    @PatchMapping("/{planId}/deactivate")
    @Operation(summary = "Desativar um plano SaaS preservando academias já vinculadas")
    public PlanResponse deactivate(
            @PathVariable UUID planId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return planService.deactivate(actorId(authenticatedUser), planId);
    }

    @PatchMapping("/{planId}/reactivate")
    @Operation(summary = "Reativar um plano SaaS")
    public PlanResponse reactivate(
            @PathVariable UUID planId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return planService.reactivate(actorId(authenticatedUser), planId);
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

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

/** Gestão administrativa de academias reservada ao Administrador da Plataforma (ACA-01). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@RequestMapping("/api/v1/admin/academies")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração de Academias",
        description =
                "Cadastro, consulta, atualização e ativação/desativação de academias pelo"
                        + " Administrador da Plataforma.")
public class AdminAcademyController {

    private final AcademyService academyService;
    private final AcademyPlanUsageService planUsageService;

    public AdminAcademyController(
            AcademyService academyService, AcademyPlanUsageService planUsageService) {
        this.academyService = academyService;
        this.planUsageService = planUsageService;
    }

    @PostMapping
    @Operation(summary = "Cadastrar uma nova academia")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Academia cadastrada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da academia inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AcademyResponse> create(
            @Valid @RequestBody SaveAcademyRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        AcademyResponse created =
                academyService.create(actorId(authenticatedUser), request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{academyId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Listar academias cadastradas")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lista de academias retornada."),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<AcademyResponse> list(@RequestParam(required = false) Boolean active) {
        return academyService.list(active);
    }

    @GetMapping("/{academyId}")
    @Operation(summary = "Consultar academia por identificador")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Academia encontrada."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador da academia inválido.",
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
    public AcademyResponse getById(@PathVariable UUID academyId) {
        return academyService.getById(academyId);
    }

    @PutMapping("/{academyId}")
    @Operation(summary = "Atualizar dados cadastrais de uma academia")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Academia atualizada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou dados da academia inválidos.",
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
    public AcademyResponse update(
            @PathVariable UUID academyId,
            @Valid @RequestBody SaveAcademyRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return academyService.update(actorId(authenticatedUser), academyId, request.toCommand());
    }

    @PatchMapping("/{academyId}/deactivate")
    @Operation(summary = "Desativar uma academia preservando vínculos e histórico")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Academia desativada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador da academia inválido.",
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
    public AcademyResponse deactivate(
            @PathVariable UUID academyId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return academyService.deactivate(actorId(authenticatedUser), academyId);
    }

    @PatchMapping("/{academyId}/reactivate")
    @Operation(summary = "Reativar uma academia desativada")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Academia reativada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador da academia inválido.",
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
    public AcademyResponse reactivate(
            @PathVariable UUID academyId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return academyService.reactivate(actorId(authenticatedUser), academyId);
    }

    @GetMapping("/{academyId}/plan-usage")
    @Operation(summary = "Consultar plano atual e consumo agregado frente aos limites (SAAS-05)")
    public AcademyPlanUsageResponse getPlanUsage(@PathVariable UUID academyId) {
        return planUsageService.getUsage(academyId);
    }

    @PatchMapping("/{academyId}/plan")
    @Operation(summary = "Atribuir, alterar ou remover o plano SaaS de uma academia (SAAS-05)")
    public AcademyResponse assignPlan(
            @PathVariable UUID academyId,
            @Valid @RequestBody AssignAcademyPlanRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return academyService.assignPlan(
                actorId(authenticatedUser), academyId, request.planId());
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

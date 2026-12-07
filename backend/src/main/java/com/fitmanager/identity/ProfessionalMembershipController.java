package com.fitmanager.identity;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequirePlatformAdmin;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Criação de vínculo entre profissional e academia sob governança administrativa ou escopo local. */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Vínculos de Profissionais",
        description =
                "Vinculação de profissionais a academias pelo Administrador da Plataforma ou por"
                        + " profissional ativo no escopo da própria academia.")
public class ProfessionalMembershipController {

    private final AccessProvisioningService accessProvisioningService;

    public ProfessionalMembershipController(AccessProvisioningService accessProvisioningService) {
        this.accessProvisioningService = accessProvisioningService;
    }

    @PostMapping("/api/v1/admin/academies/{academyId}/professionals")
    @RequirePlatformAdmin
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Vincular profissional a uma academia pelo Administrador da Plataforma")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Vínculo profissional criado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou dados do profissional inválidos.",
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
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Vínculo profissional ativo já existente para este usuário na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Academia ou conta de usuário inativa.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalMembershipResponse linkByPlatformAdmin(
            @PathVariable UUID academyId,
            @Valid @RequestBody LinkProfessionalRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        ProvisionAccessResult result =
                accessProvisioningService.provisionByPlatformAdmin(
                        principal.isPlatformAdmin(),
                        principal.getUserId(),
                        academyId,
                        request.toCommand());
        return ProfessionalMembershipResponse.from(result);
    }

    @PostMapping("/api/v1/professionals")
    @RequireAcademyProfessional
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Vincular profissional na academia autenticada do profissional solicitante",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Vínculo profissional criado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do profissional ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a profissional ativo na academia selecionada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Vínculo profissional ativo já existente para este usuário na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Escopo ambíguo sem X-Academy-Id, academia inativa ou conta de usuário"
                                + " inativa.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalMembershipResponse linkInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Valid @RequestBody LinkProfessionalRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID actorUserId =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                        .getUserId();
        ProvisionAccessResult result =
                accessProvisioningService.provisionInAcademy(
                        academyScope, actorUserId, request.toCommand());
        return ProfessionalMembershipResponse.from(result);
    }
}

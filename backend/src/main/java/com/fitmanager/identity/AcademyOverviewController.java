package com.fitmanager.identity;

import com.fitmanager.common.exception.UnauthorizedException;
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
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Visão administrativa consolidada da academia para profissionais e administração global. */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Visão Administrativa da Academia",
        description =
                "Consulta consolidada de dados cadastrais e contadores agregados de profissionais"
                        + " e alunos vinculados à academia.")
public class AcademyOverviewController {

    private final AcademyOverviewService academyOverviewService;

    public AcademyOverviewController(AcademyOverviewService academyOverviewService) {
        this.academyOverviewService = academyOverviewService;
    }

    @GetMapping("/api/v1/academy/overview")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar visão administrativa consolidada da academia autenticada",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Visão administrativa retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Cabeçalho X-Academy-Id inválido.",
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
                responseCode = "422",
                description = "Escopo ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AcademyOverviewResponse getOverviewInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope) {
        return academyOverviewService.getOverviewInAcademy(academyScope);
    }

    @GetMapping("/api/v1/admin/academies/{academyId}/overview")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Consultar visão administrativa consolidada de uma academia pelo"
                            + " Administrador da Plataforma")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Visão administrativa retornada."),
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
    public AcademyOverviewResponse getOverviewByPlatformAdmin(
            @PathVariable UUID academyId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null) {
            throw new UnauthorizedException("Token de autenticação ausente ou inválido.");
        }
        return academyOverviewService.getOverviewByPlatformAdmin(
                authenticatedUser.isPlatformAdmin(), academyId);
    }
}

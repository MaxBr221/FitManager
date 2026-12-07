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
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Listagem, consulta, edição cadastral, reemissão de convite e desativação/reativação de
 * profissionais vinculados.
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Gestão de Profissionais",
        description =
                "Consulta, listagem, atualização cadastral, reemissão de convites e"
                        + " desativação/reativação de profissionais no escopo da academia ou pelo"
                        + " Administrador da Plataforma.")
public class ProfessionalManagementController {

    private final ProfessionalManagementService professionalManagementService;

    public ProfessionalManagementController(
            ProfessionalManagementService professionalManagementService) {
        this.professionalManagementService = professionalManagementService;
    }

    @GetMapping("/api/v1/professionals")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar profissionais vinculados à academia autenticada",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lista de profissionais retornada."),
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
    public List<ProfessionalResponse> listInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @RequestParam(required = false) Boolean active) {
        return professionalManagementService.listInAcademy(academyScope, active);
    }

    @GetMapping("/api/v1/professionals/{membershipId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar profissional vinculado pelo identificador do vínculo",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Profissional encontrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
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
                responseCode = "404",
                description = "Profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Escopo ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse getByIdInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID membershipId) {
        return professionalManagementService.getByIdInAcademy(academyScope, membershipId);
    }

    @PutMapping("/api/v1/professionals/{membershipId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Atualizar dados cadastrais básicos de profissional da academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Profissional atualizado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados inválidos ou cabeçalho X-Academy-Id inválido.",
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
                responseCode = "404",
                description = "Profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Vínculo/usuário/academia inativos, escopo ambíguo ou usuário com vínculo"
                                + " em outra academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse updateInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID membershipId,
            @Valid @RequestBody UpdateProfessionalRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.updateInAcademy(
                academyScope, actorId(authenticatedUser), membershipId, request.toCommand());
    }

    @PostMapping("/api/v1/professionals/{membershipId}/reissue-invite")
    @RequireAcademyProfessional
    @Operation(
            summary = "Reemitir convite de ativação de profissional pendente na academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Convite reemitido com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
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
                responseCode = "404",
                description = "Profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Conta não está pendente de ativação, vínculo/academia inativos ou escopo"
                                + " ambíguo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ReissueProfessionalInviteResponse reissueInviteInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.reissueInviteInAcademy(
                academyScope, actorId(authenticatedUser), membershipId);
    }

    @PatchMapping("/api/v1/professionals/{membershipId}/deactivate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Desativar vínculo profissional na academia preservando histórico",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Vínculo profissional desativado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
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
                responseCode = "404",
                description = "Profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Autodesativação não permitida, academia inativa ou escopo ambíguo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse deactivateInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.deactivateInAcademy(
                academyScope, actorId(authenticatedUser), membershipId);
    }

    @PatchMapping("/api/v1/professionals/{membershipId}/reactivate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Reativar vínculo profissional desativado na academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Vínculo profissional reativado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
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
                responseCode = "404",
                description = "Profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Academia inativa, conta de usuário desativada ou escopo ambíguo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse reactivateInAcademy(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.reactivateInAcademy(
                academyScope, actorId(authenticatedUser), membershipId);
    }

    @GetMapping("/api/v1/admin/academies/{academyId}/professionals")
    @RequirePlatformAdmin
    @Operation(
            summary = "Listar profissionais de uma academia pelo Administrador da Plataforma")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lista de profissionais retornada."),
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
    public List<ProfessionalResponse> listByPlatformAdmin(
            @PathVariable UUID academyId,
            @RequestParam(required = false) Boolean active,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.listByPlatformAdmin(
                requirePlatformAdminFlag(authenticatedUser), academyId, active);
    }

    @GetMapping("/api/v1/admin/academies/{academyId}/professionals/{membershipId}")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Consultar profissional de uma academia pelo Administrador da Plataforma")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Profissional encontrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador inválido.",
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
                description = "Academia ou profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse getByIdByPlatformAdmin(
            @PathVariable UUID academyId,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.getByIdByPlatformAdmin(
                requirePlatformAdminFlag(authenticatedUser), academyId, membershipId);
    }

    @PutMapping("/api/v1/admin/academies/{academyId}/professionals/{membershipId}")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Atualizar profissional de uma academia pelo Administrador da Plataforma")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Profissional atualizado com sucesso."),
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
                description = "Academia ou profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Academia, vínculo ou conta de usuário inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse updateByPlatformAdmin(
            @PathVariable UUID academyId,
            @PathVariable UUID membershipId,
            @Valid @RequestBody UpdateProfessionalRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.updateByPlatformAdmin(
                requirePlatformAdminFlag(authenticatedUser),
                actorId(authenticatedUser),
                academyId,
                membershipId,
                request.toCommand());
    }

    @PostMapping("/api/v1/admin/academies/{academyId}/professionals/{membershipId}/reissue-invite")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Reemitir convite de ativação de profissional pelo Administrador da"
                            + " Plataforma")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Convite reemitido com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador inválido.",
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
                description = "Academia ou profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Conta não está pendente de ativação ou academia/vínculo estão inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ReissueProfessionalInviteResponse reissueInviteByPlatformAdmin(
            @PathVariable UUID academyId,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.reissueInviteByPlatformAdmin(
                requirePlatformAdminFlag(authenticatedUser),
                actorId(authenticatedUser),
                academyId,
                membershipId);
    }

    @PatchMapping("/api/v1/admin/academies/{academyId}/professionals/{membershipId}/deactivate")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Desativar vínculo profissional preservando histórico pelo Administrador da"
                            + " Plataforma")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Vínculo profissional desativado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador inválido.",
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
                description = "Academia ou profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Academia inativa.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse deactivateByPlatformAdmin(
            @PathVariable UUID academyId,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.deactivateByPlatformAdmin(
                requirePlatformAdminFlag(authenticatedUser),
                actorId(authenticatedUser),
                academyId,
                membershipId);
    }

    @PatchMapping("/api/v1/admin/academies/{academyId}/professionals/{membershipId}/reactivate")
    @RequirePlatformAdmin
    @Operation(
            summary =
                    "Reativar vínculo profissional desativado pelo Administrador da Plataforma")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Vínculo profissional reativado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador inválido.",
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
                description = "Academia ou profissional não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Academia inativa ou conta de usuário desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ProfessionalResponse reactivateByPlatformAdmin(
            @PathVariable UUID academyId,
            @PathVariable UUID membershipId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return professionalManagementService.reactivateByPlatformAdmin(
                requirePlatformAdminFlag(authenticatedUser),
                actorId(authenticatedUser),
                academyId,
                membershipId);
    }

    private static AuthenticatedUser requireAuthenticatedUser(
            AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
    }

    private static boolean requirePlatformAdminFlag(AuthenticatedUser authenticatedUser) {
        return requireAuthenticatedUser(authenticatedUser).isPlatformAdmin();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return requireAuthenticatedUser(authenticatedUser).getUserId();
    }
}

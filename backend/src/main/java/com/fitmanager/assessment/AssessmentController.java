package com.fitmanager.assessment;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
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
import java.net.URI;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados de registro biométrico, consulta individual e atualização de peso/altura/%
 * de gordura de Avaliações Físicas no escopo autenticado da academia (AVA-02).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Avaliações Físicas",
        description =
                "Registro e atualização de dados biométricos opcionais de Avaliações Físicas no"
                        + " escopo autenticado da academia.")
public class AssessmentController {

    private final AssessmentService assessmentService;

    public AssessmentController(AssessmentService assessmentService) {
        this.assessmentService =
                Objects.requireNonNull(
                        assessmentService, "assessmentService não pode ser nulo.");
    }

    @PostMapping("/students/{studentId}/assessments")
    @RequireAcademyProfessional
    @Operation(
            summary = "Registrar avaliação física inicial com peso e altura opcionais",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Avaliação física criada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da avaliação, UUID do aluno ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, vínculo/usuário de"
                                + " aluno inativo ou dados fora das regras de domínio (academia"
                                + " inativa no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentResponse> create(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID studentId,
            @Valid @RequestBody CreateAssessmentRequest request) {
        AssessmentResponse created =
                assessmentService.create(
                        academyScope, actorId(authenticatedUser), studentId, request.toCommand());
        return ResponseEntity.created(assessmentLocation(created.id())).body(created);
    }

    @GetMapping("/assessments/{assessmentId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar uma avaliação física por identificador",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Avaliação física encontrada."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador da avaliação ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Avaliação não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentResponse> getById(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID assessmentId) {
        return ResponseEntity.ok(assessmentService.getById(academyScope, assessmentId));
    }

    @PatchMapping("/assessments/{assessmentId}/biometrics")
    @RequireAcademyProfessional
    @Operation(
            summary = "Atualizar ou limpar peso, altura e % de gordura da avaliação física",
            description =
                    "Substitui conjuntamente weightKg, heightCm e bodyFatPercent; enviar null ou"
                            + " omitir um campo limpa seu valor.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Dados biométricos atualizados."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados biométricos, identificador ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Avaliação não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, vínculo/usuário de"
                                + " aluno inativo ou dados fora das regras de domínio (academia"
                                + " inativa no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentResponse> updateBiometrics(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID assessmentId,
            @Valid @RequestBody UpdateAssessmentBiometricsRequest request) {
        return ResponseEntity.ok(
                assessmentService.updateBiometrics(
                        academyScope, assessmentId, request.toCommand()));
    }

    private static URI assessmentLocation(UUID assessmentId) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/assessments/{assessmentId}")
                .buildAndExpand(assessmentId)
                .toUri();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

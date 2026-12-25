package com.fitmanager.assessment;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequireAcademyStudent;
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
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados de registro, atualização, histórico paginado e comparação determinística
 * de Avaliações Físicas no escopo autenticado da academia (AVA-02 a AVA-05).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Avaliações Físicas",
        description =
                "Registro e atualização de biometria, medidas corporais e observações opcionais"
                        + " de Avaliações Físicas no escopo autenticado da academia.")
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
            summary = "Registrar avaliação física com biometria, medidas e observações opcionais",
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
                                + " aluno inativo, caracteres de controle inválidos em observações"
                                + " ou dados fora das regras de domínio (academia inativa no escopo"
                                + " retorna 403).",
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
                                + " aluno inativo, caracteres de controle inválidos em observações"
                                + " ou dados fora das regras de domínio (academia inativa no escopo"
                                + " retorna 403).",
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

    @PatchMapping("/assessments/{assessmentId}/measurements")
    @RequireAcademyProfessional
    @Operation(
            summary = "Atualizar ou limpar medidas corporais opcionais da avaliação física",
            description =
                    "Substitui conjuntamente as 11 circunferências em centímetros; enviar null ou"
                            + " omitir uma medida limpa seu valor.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Medidas corporais atualizadas."),
        @ApiResponse(
                responseCode = "400",
                description = "Medidas, identificador ou cabeçalho inválidos.",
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
                                + " aluno inativo, caracteres de controle inválidos em observações"
                                + " ou dados fora das regras de domínio (academia inativa no escopo"
                                + " retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentResponse> updateMeasurements(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID assessmentId,
            @Valid @RequestBody BodyMeasurementsRequest request) {
        return ResponseEntity.ok(
                assessmentService.updateMeasurements(
                        academyScope, assessmentId, request.toBodyMeasurements()));
    }

    @PatchMapping("/assessments/{assessmentId}/observations")
    @RequireAcademyProfessional
    @Operation(
            summary = "Atualizar ou limpar observações opcionais da avaliação física",
            description =
                    "Permite texto multilinha de até 2000 caracteres; enviar null ou string em"
                            + " branco remove as observações.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Observações atualizadas."),
        @ApiResponse(
                responseCode = "400",
                description = "Observações, identificador ou cabeçalho inválidos.",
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
                                + " aluno inativo ou caracteres de controle inválidos (academia"
                                + " inativa no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentResponse> updateObservations(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID assessmentId,
            @Valid @RequestBody UpdateAssessmentObservationsRequest request) {
        return ResponseEntity.ok(
                assessmentService.updateObservations(
                        academyScope, assessmentId, request.observations()));
    }

    @GetMapping("/students/{studentId}/assessments")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar histórico paginado de avaliações físicas de um aluno",
            description =
                    "Retorna avaliações ordenadas da mais recente para a mais antiga (assessedOn"
                            + " DESC, createdAt DESC, id DESC), preservando leitura histórica"
                            + " mesmo para alunos desativados.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página do histórico de avaliações."),
        @ApiResponse(
                responseCode = "400",
                description = "Paginação, datas, UUID do aluno ou cabeçalho inválidos.",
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
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou período inválido"
                                + " (from > to).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentPageResponse> listByStudent(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        AssessmentHistoryQuery query = AssessmentHistoryQuery.of(from, to, page, size);
        return ResponseEntity.ok(assessmentService.listByStudent(academyScope, studentId, query));
    }

    @GetMapping("/students/me/assessments")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar histórico próprio paginado de avaliações físicas do aluno",
            description =
                    "Retorna exclusivamente as avaliações do aluno autenticado sem expor"
                            + " observations ou authorUserId.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o aluno possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página do histórico próprio."),
        @ApiResponse(
                responseCode = "400",
                description = "Paginação, datas ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a aluno ativo na academia ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Cadastro de aluno não encontrado na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, vínculo/usuário inativo"
                                + " ou período inválido (from > to).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<StudentAssessmentPageResponse> listOwn(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        AssessmentHistoryQuery query = AssessmentHistoryQuery.of(from, to, page, size);
        return ResponseEntity.ok(
                assessmentService.listOwn(academyScope, actorId(authenticatedUser), query));
    }

    @GetMapping("/students/{studentId}/assessments/comparison")
    @RequireAcademyProfessional
    @Operation(
            summary = "Comparar avaliações físicas de um aluno e obter série para gráficos",
            description =
                    "Calcula deltas determinísticos em BigDecimal entre a primeira e a mais"
                            + " recente avaliação do período (ou entre baseId e targetId) e"
                            + " retorna série cronológica para gráficos (até 100 pontos).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Comparativo e série cronológica."),
        @ApiResponse(
                responseCode = "400",
                description = "Datas, UUIDs ou cabeçalho inválidos.",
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
                description = "Aluno ou avaliação não encontrados na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, período inválido (from > to) ou apenas"
                                + " um dos parâmetros baseId/targetId informado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentComparisonResponse> compareByStudent(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(required = false) UUID baseId,
            @RequestParam(required = false) UUID targetId) {
        return ResponseEntity.ok(
                assessmentService.compareByStudent(
                        academyScope, studentId, from, to, baseId, targetId));
    }

    @GetMapping("/students/me/assessments/comparison")
    @RequireAcademyStudent
    @Operation(
            summary = "Comparar avaliações físicas próprias do aluno e obter série para gráficos",
            description =
                    "Retorna exclusivamente os dados do aluno autenticado sem observations ou"
                            + " authorUserId, com deltas em BigDecimal e série cronológica (até"
                            + " 100 pontos).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o aluno possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Comparativo e série cronológica."),
        @ApiResponse(
                responseCode = "400",
                description = "Datas, UUIDs ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a aluno ativo na academia ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Cadastro de aluno ou avaliação não encontrados na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, período inválido (from > to) ou apenas"
                                + " um dos parâmetros baseId/targetId informado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<AssessmentComparisonResponse> compareOwn(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(required = false) UUID baseId,
            @RequestParam(required = false) UUID targetId) {
        return ResponseEntity.ok(
                assessmentService.compareOwn(
                        academyScope, actorId(authenticatedUser), from, to, baseId, targetId));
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

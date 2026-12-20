package com.fitmanager.execution;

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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints autenticados de leitura paginada de histórico e detalhe de Sessões de Treino para o
 * próprio aluno e para profissionais ativos da mesma academia (EVO-05, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Histórico de Treinos",
        description =
                "Consulta paginada e filtrável do histórico de sessões de treino do aluno e"
                        + " visualização detalhada pelo profissional autorizado.")
public class WorkoutSessionHistoryController {

    private final WorkoutSessionHistoryService historyService;

    public WorkoutSessionHistoryController(WorkoutSessionHistoryService historyService) {
        this.historyService =
                Objects.requireNonNull(historyService, "historyService não pode ser nulo.");
    }

    @GetMapping("/workout-sessions")
    @RequireAcademyStudent
    @Operation(
            summary = "Listar o histórico paginado de sessões de treino do aluno autenticado",
            description =
                    "Retorna as sessões ordenadas da mais recente para a mais antiga (startedAt"
                            + " DESC, id DESC) com resumo planejado vs realizado (summary).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de histórico retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de filtro, paginação ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a aluno ativo na academia selecionada ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, vínculo inativo ou"
                                + " intervalo inválido (from > to).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutSessionHistoryPageResponse listOwn(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(description = "Filtra pelo estado da sessão.")
                    @RequestParam(required = false)
                    WorkoutSessionStatus status,
            @Parameter(description = "Filtra pela ficha de treino de origem.")
                    @RequestParam(required = false)
                    UUID workoutPlanId,
            @Parameter(description = "Início mínimo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(description = "Início máximo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "" + WorkoutSessionHistoryQuery.DEFAULT_PAGE)
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(description = "Itens por página (1 a 100).")
                    @RequestParam(defaultValue = "" + WorkoutSessionHistoryQuery.DEFAULT_SIZE)
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = WorkoutSessionHistoryQuery.MAX_SIZE,
                            message = "O tamanho da página deve ser no máximo 100.")
                    int size) {
        return historyService.listOwn(
                academyScope,
                actorId(authenticatedUser),
                new WorkoutSessionHistoryQuery(status, workoutPlanId, from, to, page, size));
    }

    @GetMapping("/students/{studentId}/workout-sessions")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar o histórico paginado de sessões de treino de um aluno",
            description =
                    "Permite que profissionais ativos da academia consultem o histórico de"
                            + " qualquer aluno da mesma academia, inclusive alunos desativados.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de histórico retornada."),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificador, parâmetros de filtro/paginação ou cabeçalho X-Academy-Id"
                                + " inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou intervalo inválido"
                                + " (from > to).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutSessionHistoryPageResponse listByStudent(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Parameter(description = "Filtra pelo estado da sessão.")
                    @RequestParam(required = false)
                    WorkoutSessionStatus status,
            @Parameter(description = "Filtra pela ficha de treino de origem.")
                    @RequestParam(required = false)
                    UUID workoutPlanId,
            @Parameter(description = "Início mínimo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(description = "Início máximo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "" + WorkoutSessionHistoryQuery.DEFAULT_PAGE)
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(description = "Itens por página (1 a 100).")
                    @RequestParam(defaultValue = "" + WorkoutSessionHistoryQuery.DEFAULT_SIZE)
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = WorkoutSessionHistoryQuery.MAX_SIZE,
                            message = "O tamanho da página deve ser no máximo 100.")
                    int size) {
        return historyService.listByStudent(
                academyScope,
                studentId,
                new WorkoutSessionHistoryQuery(status, workoutPlanId, from, to, page, size));
    }

    @GetMapping("/students/{studentId}/workout-sessions/{sessionId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar os detalhes completos de uma sessão de treino de um aluno",
            description =
                    "Retorna exercícios ordenados com origin, prescribed, performed, sets e"
                            + " summary. Permite leitura histórica de alunos desativados da mesma"
                            + " academia.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Detalhes da sessão retornados."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificadores ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description =
                        "Aluno ou sessão não encontrada para este aluno na academia selecionada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutSessionResponse getByStudentAndId(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @PathVariable UUID sessionId) {
        return historyService.getByStudentAndId(academyScope, studentId, sessionId);
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

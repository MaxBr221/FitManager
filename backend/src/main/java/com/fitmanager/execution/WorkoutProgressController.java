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
 * Endpoints autenticados de indicadores determinísticos de frequência e evolução de cargas sobre
 * registros reais concluídos para o próprio aluno e para profissionais ativos da mesma academia
 * (EVO-06, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Evolução e Frequência",
        description =
                "Indicadores de frequência real (sessões COMPLETED) e evolução de cargas por"
                        + " exercício (séries concluídas).")
public class WorkoutProgressController {

    private final WorkoutProgressService progressService;

    public WorkoutProgressController(WorkoutProgressService progressService) {
        this.progressService =
                Objects.requireNonNull(progressService, "progressService não pode ser nulo.");
    }

    @GetMapping("/workout-sessions/frequency")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar a frequência real de treinos do aluno autenticado",
            description =
                    "Considera exclusivamente sessões COMPLETED na janela UTC (padrão: últimos 30"
                            + " dias inclusivos, máximo 366 dias).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Indicadores de frequência retornados."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de período ou cabeçalho X-Academy-Id inválidos.",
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
                        "Contexto multi-academia ambíguo, vínculo inativo ou intervalo inválido"
                                + " (from > to ou acima de 366 dias).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutFrequencyResponse getOwnFrequency(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(description = "Início mínimo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(description = "Início máximo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to) {
        return progressService.getOwnFrequency(academyScope, actorId(authenticatedUser), from, to);
    }

    @GetMapping("/workout-sessions/exercises/{exerciseId}/progression")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar a evolução de cargas do aluno autenticado em um exercício",
            description =
                    "Agrupa exclusivamente séries concluídas (completed = true) de sessões"
                            + " COMPLETED em ordem cronológica ascendente.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Evolução de cargas retornada."),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificador do exercício, parâmetros de período ou cabeçalho"
                                + " X-Academy-Id inválidos.",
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
                        "Contexto multi-academia ambíguo, vínculo inativo ou intervalo inválido"
                                + " (from > to ou acima de 366 dias).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExerciseProgressionResponse getOwnExerciseProgression(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID exerciseId,
            @Parameter(description = "Início mínimo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(description = "Início máximo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to) {
        return progressService.getOwnExerciseProgression(
                academyScope, actorId(authenticatedUser), exerciseId, from, to);
    }

    @GetMapping("/students/{studentId}/workout-sessions/frequency")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar a frequência real de treinos de um aluno",
            description =
                    "Permite que profissionais ativos consultem a frequência de qualquer aluno da"
                            + " mesma academia, inclusive alunos desativados.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Indicadores de frequência retornados."),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificador do aluno, parâmetros de período ou cabeçalho X-Academy-Id"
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
                        "Contexto multi-academia ambíguo ou intervalo inválido (from > to ou acima"
                                + " de 366 dias).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutFrequencyResponse getStudentFrequency(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Parameter(description = "Início mínimo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(description = "Início máximo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to) {
        return progressService.getStudentFrequency(academyScope, studentId, from, to);
    }

    @GetMapping("/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar a evolução de cargas de um aluno em um exercício",
            description =
                    "Permite que profissionais ativos consultem a evolução real de qualquer aluno"
                            + " da mesma academia, inclusive alunos desativados.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Evolução de cargas retornada."),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificadores, parâmetros de período ou cabeçalho X-Academy-Id"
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
                        "Contexto multi-academia ambíguo ou intervalo inválido (from > to ou acima"
                                + " de 366 dias).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExerciseProgressionResponse getStudentExerciseProgression(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @PathVariable UUID exerciseId,
            @Parameter(description = "Início mínimo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @Parameter(description = "Início máximo em UTC (ISO-8601, inclusivo).")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to) {
        return progressService.getStudentExerciseProgression(
                academyScope, studentId, exerciseId, from, to);
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

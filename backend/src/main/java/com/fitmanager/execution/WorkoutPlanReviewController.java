package com.fitmanager.execution;

import com.fitmanager.common.tenancy.AcademyScope;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint exclusivo do profissional para listar alertas puramente informativos de fichas liberadas
 * que podem precisar de revisão humana, sem alterações automáticas (EVO-08, §§7.3–7.4).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-plans")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Evolução e Frequência",
        description =
                "Indicadores de frequência real, evolução de cargas, alunos sem registros recentes"
                        + " e alertas informativos de revisão de fichas.")
public class WorkoutPlanReviewController {

    private final WorkoutPlanReviewService reviewService;

    public WorkoutPlanReviewController(WorkoutPlanReviewService reviewService) {
        this.reviewService =
                Objects.requireNonNull(reviewService, "reviewService não pode ser nulo.");
    }

    @GetMapping("/review-alerts")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar alertas informativos de fichas liberadas candidatas à revisão",
            description =
                    "Avalia em modo somente leitura as fichas RELEASED de alunos ativos da academia"
                            + " segundo critérios objetivos (EXPIRED, EXPIRING_SOON,"
                            + " NO_RECENT_ACTIVITY, STALE_AGE e HIGH_USAGE), ordenados por"
                            + " urgência. Nenhuma ficha é alterada automaticamente.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de alertas de revisão retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de filtro/paginação ou cabeçalho X-Academy-Id inválidos.",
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
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutPlanReviewPageResponse listAlerts(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "Filtra fichas que apresentem o motivo informado.")
                    @RequestParam(required = false)
                    WorkoutPlanReviewReason reason,
            @Parameter(description = "Dias para alerta de vencimento próximo (1 a 90).")
                    @RequestParam(
                            defaultValue = "" + WorkoutPlanReviewQuery.DEFAULT_EXPIRING_SOON_DAYS)
                    @Min(
                            value = WorkoutPlanReviewQuery.MIN_EXPIRING_SOON_DAYS,
                            message =
                                    "expiringSoonDays deve ser no mínimo "
                                            + WorkoutPlanReviewQuery.MIN_EXPIRING_SOON_DAYS
                                            + ".")
                    @Max(
                            value = WorkoutPlanReviewQuery.MAX_EXPIRING_SOON_DAYS,
                            message =
                                    "expiringSoonDays deve ser no máximo "
                                            + WorkoutPlanReviewQuery.MAX_EXPIRING_SOON_DAYS
                                            + ".")
                    int expiringSoonDays,
            @Parameter(description = "Idade mínima da ficha liberada em dias (7 a 365).")
                    @RequestParam(defaultValue = "" + WorkoutPlanReviewQuery.DEFAULT_PLAN_AGE_DAYS)
                    @Min(
                            value = WorkoutPlanReviewQuery.MIN_PLAN_AGE_DAYS,
                            message =
                                    "planAgeDays deve ser no mínimo "
                                            + WorkoutPlanReviewQuery.MIN_PLAN_AGE_DAYS
                                            + ".")
                    @Max(
                            value = WorkoutPlanReviewQuery.MAX_PLAN_AGE_DAYS,
                            message =
                                    "planAgeDays deve ser no máximo "
                                            + WorkoutPlanReviewQuery.MAX_PLAN_AGE_DAYS
                                            + ".")
                    int planAgeDays,
            @Parameter(description = "Quantidade mínima de sessões concluídas (1 a 200).")
                    @RequestParam(
                            defaultValue =
                                    "" + WorkoutPlanReviewQuery.DEFAULT_COMPLETED_SESSIONS_THRESHOLD)
                    @Min(
                            value = WorkoutPlanReviewQuery.MIN_COMPLETED_SESSIONS_THRESHOLD,
                            message =
                                    "completedSessionsThreshold deve ser no mínimo "
                                            + WorkoutPlanReviewQuery
                                                    .MIN_COMPLETED_SESSIONS_THRESHOLD
                                            + ".")
                    @Max(
                            value = WorkoutPlanReviewQuery.MAX_COMPLETED_SESSIONS_THRESHOLD,
                            message =
                                    "completedSessionsThreshold deve ser no máximo "
                                            + WorkoutPlanReviewQuery
                                                    .MAX_COMPLETED_SESSIONS_THRESHOLD
                                            + ".")
                    int completedSessionsThreshold,
            @Parameter(description = "Dias sem sessão concluída na ficha (1 a 365).")
                    @RequestParam(
                            defaultValue = "" + WorkoutPlanReviewQuery.DEFAULT_INACTIVITY_DAYS)
                    @Min(
                            value = WorkoutPlanReviewQuery.MIN_INACTIVITY_DAYS,
                            message =
                                    "inactivityDays deve ser no mínimo "
                                            + WorkoutPlanReviewQuery.MIN_INACTIVITY_DAYS
                                            + ".")
                    @Max(
                            value = WorkoutPlanReviewQuery.MAX_INACTIVITY_DAYS,
                            message =
                                    "inactivityDays deve ser no máximo "
                                            + WorkoutPlanReviewQuery.MAX_INACTIVITY_DAYS
                                            + ".")
                    int inactivityDays,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "" + WorkoutPlanReviewQuery.DEFAULT_PAGE)
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(
                            description =
                                    "Itens por página (1 a " + WorkoutPlanReviewQuery.MAX_SIZE + ").")
                    @RequestParam(defaultValue = "" + WorkoutPlanReviewQuery.DEFAULT_SIZE)
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = WorkoutPlanReviewQuery.MAX_SIZE,
                            message =
                                    "O tamanho da página deve ser no máximo "
                                            + WorkoutPlanReviewQuery.MAX_SIZE
                                            + ".")
                    int size) {
        return reviewService.listAlerts(
                academyScope,
                new WorkoutPlanReviewQuery(
                        reason,
                        expiringSoonDays,
                        planAgeDays,
                        completedSessionsThreshold,
                        inactivityDays,
                        page,
                        size));
    }
}

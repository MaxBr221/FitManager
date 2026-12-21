package com.fitmanager.dashboard;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.execution.WorkoutPlanReviewPageResponse;
import com.fitmanager.execution.WorkoutPlanReviewQuery;
import com.fitmanager.execution.WorkoutPlanReviewReason;
import com.fitmanager.execution.WorkoutPlanReviewService;
import com.fitmanager.execution.WorkoutSessionStatus;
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
import jakarta.validation.constraints.Size;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints do painel operacional do profissional no escopo autenticado da academia (DSH-01,
 * DSH-02, DSH-03, DSH-04, DSH-05).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/dashboard")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Painel do Profissional",
        description = "Resumo operacional de alunos ativos e acompanhamento da academia.")
public class DashboardController {

    private static final int DEFAULT_PENDING_REVIEWS_LIMIT = 5;
    private static final int MAX_PENDING_REVIEWS_LIMIT = 50;

    private final DashboardSummaryService dashboardSummaryService;
    private final DashboardStudentsService dashboardStudentsService;
    private final WorkoutPlanReviewService workoutPlanReviewService;
    private final DashboardRecentActivityService dashboardRecentActivityService;
    private final DashboardQuickActionsService dashboardQuickActionsService;

    public DashboardController(
            DashboardSummaryService dashboardSummaryService,
            DashboardStudentsService dashboardStudentsService,
            WorkoutPlanReviewService workoutPlanReviewService,
            DashboardRecentActivityService dashboardRecentActivityService,
            DashboardQuickActionsService dashboardQuickActionsService) {
        this.dashboardSummaryService =
                Objects.requireNonNull(
                        dashboardSummaryService, "dashboardSummaryService não pode ser nulo.");
        this.dashboardStudentsService =
                Objects.requireNonNull(
                        dashboardStudentsService, "dashboardStudentsService não pode ser nulo.");
        this.workoutPlanReviewService =
                Objects.requireNonNull(
                        workoutPlanReviewService, "workoutPlanReviewService não pode ser nulo.");
        this.dashboardRecentActivityService =
                Objects.requireNonNull(
                        dashboardRecentActivityService,
                        "dashboardRecentActivityService não pode ser nulo.");
        this.dashboardQuickActionsService =
                Objects.requireNonNull(
                        dashboardQuickActionsService,
                        "dashboardQuickActionsService não pode ser nulo.");
    }

    @GetMapping("/summary")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar o resumo operacional de alunos da academia",
            description =
                    "Retorna a contagem exata de alunos operacionais (vínculo ativo e conta"
                            + " ACTIVE), total de vínculos ativos, pendentes de ativação,"
                            + " desativados e quantidade de fichas pendentes de revisão"
                            + " (plansNeedingReviewCount).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resumo do painel retornado."),
        @ApiResponse(
                responseCode = "400",
                description = "Cabeçalho X-Academy-Id inválido.",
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
    public DashboardSummaryResponse getSummary(
            @Parameter(hidden = true) AcademyScope academyScope) {
        return dashboardSummaryService.getSummary(academyScope);
    }

    @GetMapping("/students-overview")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar alunos e suas fichas de forma organizada e paginada",
            description =
                    "Combina cada aluno com sua ficha RELEASED atual (incluindo indicador de"
                            + " vigência UTC) e contagens em lote de fichas DRAFT e ARCHIVED.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página organizada de alunos e fichas."),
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
    public DashboardStudentsPageResponse listStudentsOverview(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(
                            description =
                                    "Busca case-insensitive por nome, e-mail ou título da ficha"
                                            + " liberada atual.")
                    @RequestParam(required = false)
                    @Size(
                            max = DashboardStudentsQuery.MAX_QUERY_LENGTH,
                            message =
                                    "A busca deve ter no máximo "
                                            + DashboardStudentsQuery.MAX_QUERY_LENGTH
                                            + " caracteres.")
                    String q,
            @Parameter(description = "Filtra por vínculo ativo (true) ou desativado (false).")
                    @RequestParam(required = false)
                    Boolean active,
            @Parameter(description = "Filtra pela situação das fichas do aluno.")
                    @RequestParam(required = false)
                    DashboardPlanStateFilter planState,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "" + DashboardStudentsQuery.DEFAULT_PAGE)
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(
                            description =
                                    "Itens por página (1 a " + DashboardStudentsQuery.MAX_SIZE + ").")
                    @RequestParam(defaultValue = "" + DashboardStudentsQuery.DEFAULT_SIZE)
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = DashboardStudentsQuery.MAX_SIZE,
                            message =
                                    "O tamanho da página deve ser no máximo "
                                            + DashboardStudentsQuery.MAX_SIZE
                                            + ".")
                    int size) {
        return dashboardStudentsService.list(
                academyScope, new DashboardStudentsQuery(q, active, planState, page, size));
    }

    @GetMapping("/pending-reviews")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar prévia priorizada de fichas pendentes de revisão",
            description =
                    "Reutiliza as regras informativas do EVO-08 sem alterar nenhuma ficha"
                            + " automaticamente, ordenando os alertas por urgência.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Prévia de fichas pendentes retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de filtro/limite ou cabeçalho X-Academy-Id inválidos.",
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
    public WorkoutPlanReviewPageResponse listPendingReviews(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "Filtra alertas por motivo específico.")
                    @RequestParam(required = false)
                    WorkoutPlanReviewReason reason,
            @Parameter(
                            description =
                                    "Quantidade máxima de alertas na prévia (1 a "
                                            + MAX_PENDING_REVIEWS_LIMIT
                                            + ").")
                    @RequestParam(defaultValue = "" + DEFAULT_PENDING_REVIEWS_LIMIT)
                    @Min(value = 1, message = "O limite deve ser no mínimo 1.")
                    @Max(
                            value = MAX_PENDING_REVIEWS_LIMIT,
                            message =
                                    "O limite deve ser no máximo "
                                            + MAX_PENDING_REVIEWS_LIMIT
                                            + ".")
                    int limit) {
        return workoutPlanReviewService.listAlerts(
                academyScope, WorkoutPlanReviewQuery.defaultPreview(reason, limit));
    }

    @GetMapping("/recent-activity")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar atividade recente de sessões de treino dos alunos da academia",
            description =
                    "Retorna as sessões mais recentes (startedAt DESC, id DESC) dentro da janela"
                            + " em dias informada, com resumo planejado vs realizado de cada"
                            + " sessão.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Feed de atividade recente retornado."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de filtro/janela/limite ou cabeçalho X-Academy-Id inválidos.",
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
    public DashboardRecentActivityResponse listRecentActivity(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "Filtra pelo estado da sessão.")
                    @RequestParam(required = false)
                    WorkoutSessionStatus status,
            @Parameter(
                            description =
                                    "Janela de dias para atividade recente ("
                                            + DashboardRecentActivityQuery.MIN_DAYS
                                            + " a "
                                            + DashboardRecentActivityQuery.MAX_DAYS
                                            + ").")
                    @RequestParam(defaultValue = "" + DashboardRecentActivityQuery.DEFAULT_DAYS)
                    @Min(
                            value = DashboardRecentActivityQuery.MIN_DAYS,
                            message =
                                    "A janela de dias deve ser no mínimo "
                                            + DashboardRecentActivityQuery.MIN_DAYS
                                            + ".")
                    @Max(
                            value = DashboardRecentActivityQuery.MAX_DAYS,
                            message =
                                    "A janela de dias deve ser no máximo "
                                            + DashboardRecentActivityQuery.MAX_DAYS
                                            + ".")
                    int days,
            @Parameter(
                            description =
                                    "Quantidade máxima de sessões ("
                                            + DashboardRecentActivityQuery.MIN_LIMIT
                                            + " a "
                                            + DashboardRecentActivityQuery.MAX_LIMIT
                                            + ").")
                    @RequestParam(defaultValue = "" + DashboardRecentActivityQuery.DEFAULT_LIMIT)
                    @Min(
                            value = DashboardRecentActivityQuery.MIN_LIMIT,
                            message =
                                    "O limite deve ser no mínimo "
                                            + DashboardRecentActivityQuery.MIN_LIMIT
                                            + ".")
                    @Max(
                            value = DashboardRecentActivityQuery.MAX_LIMIT,
                            message =
                                    "O limite deve ser no máximo "
                                            + DashboardRecentActivityQuery.MAX_LIMIT
                                            + ".")
                    int limit) {
        return dashboardRecentActivityService.list(
                academyScope, new DashboardRecentActivityQuery(status, days, limit));
    }

    @GetMapping("/quick-actions")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar atalhos para tarefas frequentes do profissional",
            description =
                    "Retorna catálogo determinístico de atalhos operacionais da academia com"
                            + " contadores atualizados para acompanhamento e pendências.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Atalhos rápidos retornados."),
        @ApiResponse(
                responseCode = "400",
                description = "Cabeçalho X-Academy-Id inválido.",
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
    public DashboardQuickActionsResponse listQuickActions(
            @Parameter(hidden = true) AcademyScope academyScope) {
        return dashboardQuickActionsService.list(academyScope);
    }
}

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
 * Endpoint exclusivo do profissional para identificar alunos ativos da academia sem registros
 * recentes de treino concluído (EVO-07, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-sessions")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Evolução e Frequência",
        description =
                "Indicadores de frequência real, evolução de cargas e identificação de alunos sem"
                        + " registros recentes.")
public class InactiveStudentsController {

    private final InactiveStudentsService inactiveStudentsService;

    public InactiveStudentsController(InactiveStudentsService inactiveStudentsService) {
        this.inactiveStudentsService =
                Objects.requireNonNull(
                        inactiveStudentsService, "inactiveStudentsService não pode ser nulo.");
    }

    @GetMapping("/inactive-students")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar alunos ativos sem sessões concluídas recentes",
            description =
                    "Lista alunos com vínculo ativo e conta ACTIVE cadastrados até a data de corte"
                            + " (now - days) sem nenhuma sessão COMPLETED a partir do corte."
                            + " Ordena quem nunca treinou primeiro, seguido pelo último treino mais"
                            + " antigo.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de alunos sem registros recentes."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de janela/paginação ou cabeçalho X-Academy-Id inválidos.",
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
    public InactiveStudentsPageResponse list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(
                            description =
                                    "Janela de dias sem treino concluído ("
                                            + InactiveStudentsQuery.MIN_DAYS
                                            + " a "
                                            + InactiveStudentsQuery.MAX_DAYS
                                            + ").")
                    @RequestParam(defaultValue = "" + InactiveStudentsQuery.DEFAULT_DAYS)
                    @Min(
                            value = InactiveStudentsQuery.MIN_DAYS,
                            message =
                                    "A janela de dias deve ser no mínimo "
                                            + InactiveStudentsQuery.MIN_DAYS
                                            + ".")
                    @Max(
                            value = InactiveStudentsQuery.MAX_DAYS,
                            message =
                                    "A janela de dias deve ser no máximo "
                                            + InactiveStudentsQuery.MAX_DAYS
                                            + ".")
                    int days,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "" + InactiveStudentsQuery.DEFAULT_PAGE)
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(
                            description =
                                    "Itens por página (1 a " + InactiveStudentsQuery.MAX_SIZE + ").")
                    @RequestParam(defaultValue = "" + InactiveStudentsQuery.DEFAULT_SIZE)
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = InactiveStudentsQuery.MAX_SIZE,
                            message =
                                    "O tamanho da página deve ser no máximo "
                                            + InactiveStudentsQuery.MAX_SIZE
                                            + ".")
                    int size) {
        return inactiveStudentsService.list(
                academyScope, new InactiveStudentsQuery(days, page, size));
    }
}

package com.fitmanager.workout;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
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
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint autenticado somente-leitura para o aluno consultar os exercícios prescritos de uma
 * divisão pertencente exclusivamente à sua ficha atual liberada e vigente (ALP-03, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/students/me/workout-plan/days/{workoutDayId}/exercises")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Fichas de Treino",
        description = "Consulta somente-leitura dos exercícios prescritos da ficha atual do aluno.")
public class StudentWorkoutDayExercisesController {

    private final PrescribedExerciseService prescribedExerciseService;

    public StudentWorkoutDayExercisesController(
            PrescribedExerciseService prescribedExerciseService) {
        this.prescribedExerciseService =
                Objects.requireNonNull(
                        prescribedExerciseService,
                        "prescribedExerciseService não pode ser nulo.");
    }

    @GetMapping
    @RequireAcademyStudent
    @Operation(
            summary = "Listar exercícios prescritos de uma divisão da ficha atual do aluno",
            description =
                    "Retorna em ordem de posição os exercícios prescritos (séries, repetições,"
                            + " carga sugerida, descanso e observações) de uma divisão da ficha"
                            + " liberada (RELEASED) vigente na data UTC atual.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercícios prescritos listados."),
        @ApiResponse(
                responseCode = "400",
                description = "UUID da divisão ou cabeçalho X-Academy-Id inválidos.",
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
                description =
                        "Divisão de treino não encontrada na ficha atual vigente do aluno.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou vínculo/usuário/"
                                + "academia inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<PrescribedExerciseResponse> list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID workoutDayId) {
        UUID actorUserId =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                        .getUserId();
        return prescribedExerciseService.listOwnCurrentDayExercises(
                academyScope, actorUserId, workoutDayId);
    }
}

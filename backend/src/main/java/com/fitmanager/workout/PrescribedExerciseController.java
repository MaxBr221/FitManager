package com.fitmanager.workout;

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
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados de vinculação, consulta, definição de parâmetros, reordenação,
 * movimentação entre divisões e remoção de Exercícios Prescritos no escopo da academia (TRE-05,
 * TRE-06 e TRE-07).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Exercícios Prescritos",
        description =
                "Vinculação, prescrição, reordenação, movimentação entre divisões, remoção e"
                        + " consulta de Exercícios Prescritos dentro de uma Divisão de Treino.")
public class PrescribedExerciseController {

    private final PrescribedExerciseService prescribedExerciseService;

    public PrescribedExerciseController(PrescribedExerciseService prescribedExerciseService) {
        this.prescribedExerciseService =
                Objects.requireNonNull(
                        prescribedExerciseService,
                        "prescribedExerciseService não pode ser nulo.");
    }

    @GetMapping
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar exercícios prescritos ordenados de uma divisão de treino",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercícios prescritos listados."),
        @ApiResponse(
                responseCode = "400",
                description = "UUIDs ou cabeçalho inválidos.",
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
                description = "Ficha ou divisão de treino não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<PrescribedExerciseResponse>> list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId) {
        return ResponseEntity.ok(
                prescribedExerciseService.list(academyScope, workoutPlanId, workoutDayId));
    }

    @PostMapping
    @RequireAcademyProfessional
    @Operation(
            summary = "Adicionar exercício do catálogo à divisão de treino",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Exercício adicionado à divisão."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da prescrição, UUIDs ou cabeçalho inválidos.",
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
                description =
                        "Ficha, divisão de treino ou exercício não encontrado na academia"
                                + " informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada,"
                                + " exercício desativado, vínculo/usuário inativo ou dados fora"
                                + " das regras de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PrescribedExerciseResponse> add(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @Valid @RequestBody SavePrescribedExerciseRequest request) {
        PrescribedExerciseResponse created =
                prescribedExerciseService.add(
                        academyScope, workoutPlanId, workoutDayId, request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{prescribedExerciseId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{prescribedExerciseId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar um exercício prescrito por identificador",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício prescrito encontrado."),
        @ApiResponse(
                responseCode = "400",
                description = "UUIDs ou cabeçalho inválidos.",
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
                description =
                        "Ficha, divisão de treino ou exercício prescrito não encontrado na academia"
                                + " informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PrescribedExerciseResponse> getById(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @PathVariable UUID prescribedExerciseId) {
        return ResponseEntity.ok(
                prescribedExerciseService.getById(
                        academyScope, workoutPlanId, workoutDayId, prescribedExerciseId));
    }

    @PutMapping("/{prescribedExerciseId}")
    @RequireAcademyProfessional
    @Operation(
            summary =
                    "Definir ordem, séries, repetições, carga sugerida, descanso e observações de"
                            + " um exercício prescrito",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício prescrito atualizado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da prescrição, UUIDs ou cabeçalho inválidos.",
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
                description =
                        "Ficha, divisão de treino, exercício prescrito ou exercício do catálogo não"
                                + " encontrado na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada, troca"
                                + " para exercício desativado, vínculo/usuário inativo, posição"
                                + " fora da faixa ou dados fora das regras de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PrescribedExerciseResponse> update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @PathVariable UUID prescribedExerciseId,
            @Valid @RequestBody SavePrescribedExerciseRequest request) {
        return ResponseEntity.ok(
                prescribedExerciseService.update(
                        academyScope,
                        workoutPlanId,
                        workoutDayId,
                        prescribedExerciseId,
                        request.toCommand()));
    }

    @PatchMapping("/reorder")
    @RequireAcademyProfessional
    @Operation(
            summary = "Reordenar todos os exercícios prescritos de uma divisão de treino",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercícios prescritos reordenados."),
        @ApiResponse(
                responseCode = "400",
                description = "Lista de exercícios prescritos, UUIDs ou cabeçalho inválidos.",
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
                description = "Ficha ou divisão de treino não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada,"
                                + " vínculo/usuário inativo ou lista de exercícios divergente.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<PrescribedExerciseResponse>> reorder(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @Valid @RequestBody ReorderPrescribedExercisesRequest request) {
        return ResponseEntity.ok(
                prescribedExerciseService.reorder(
                        academyScope, workoutPlanId, workoutDayId, request.toCommand()));
    }

    @PatchMapping("/{prescribedExerciseId}/move")
    @RequireAcademyProfessional
    @Operation(
            summary = "Mover exercício prescrito para outra divisão da mesma ficha de treino",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício prescrito movido."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados de movimentação, UUIDs ou cabeçalho inválidos.",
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
                description =
                        "Ficha, divisão de origem/destino ou exercício prescrito não encontrado na"
                                + " academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada,"
                                + " vínculo/usuário inativo ou posição fora da faixa permitida.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PrescribedExerciseResponse> move(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @PathVariable UUID prescribedExerciseId,
            @Valid @RequestBody MovePrescribedExerciseRequest request) {
        return ResponseEntity.ok(
                prescribedExerciseService.move(
                        academyScope,
                        workoutPlanId,
                        workoutDayId,
                        prescribedExerciseId,
                        request.toCommand()));
    }

    @DeleteMapping("/{prescribedExerciseId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Remover exercício prescrito da divisão de treino",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Exercício prescrito removido."),
        @ApiResponse(
                responseCode = "400",
                description = "UUIDs ou cabeçalho inválidos.",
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
                description =
                        "Ficha, divisão de treino ou exercício prescrito não encontrado na academia"
                                + " informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada ou"
                                + " vínculo/usuário de aluno ou academia inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @PathVariable UUID prescribedExerciseId) {
        prescribedExerciseService.delete(
                academyScope, workoutPlanId, workoutDayId, prescribedExerciseId);
        return ResponseEntity.noContent().build();
    }
}

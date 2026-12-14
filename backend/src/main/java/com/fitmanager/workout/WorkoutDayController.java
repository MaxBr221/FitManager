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
 * Endpoints autenticados de organização, reordenação e gestão de Divisões de Treino em uma Ficha
 * de Treino no escopo da academia (TRE-04).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-plans/{workoutPlanId}/days")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Divisões de Treino",
        description =
                "Organização, ordenação e edição de Divisões de Treino (A, B, C etc.) vinculadas"
                        + " a uma Ficha de Treino.")
public class WorkoutDayController {

    private final WorkoutDayService workoutDayService;

    public WorkoutDayController(WorkoutDayService workoutDayService) {
        this.workoutDayService =
                Objects.requireNonNull(
                        workoutDayService, "workoutDayService não pode ser nulo.");
    }

    @GetMapping
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar divisões de treino de uma ficha ordenadas por posição",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Divisões de treino listadas."),
        @ApiResponse(
                responseCode = "400",
                description = "UUID da ficha ou cabeçalho inválidos.",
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
                description = "Ficha de treino não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<WorkoutDayResponse>> list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId) {
        return ResponseEntity.ok(workoutDayService.list(academyScope, workoutPlanId));
    }

    @PostMapping
    @RequireAcademyProfessional
    @Operation(
            summary = "Adicionar divisão de treino ao final de uma ficha",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Divisão de treino criada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da divisão, UUID da ficha ou cabeçalho inválidos.",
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
                description = "Ficha de treino não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada,"
                                + " vínculo/usuário de aluno inativo ou dados fora das regras de"
                                + " domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutDayResponse> create(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @Valid @RequestBody SaveWorkoutDayRequest request) {
        WorkoutDayResponse created =
                workoutDayService.create(academyScope, workoutPlanId, request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{workoutDayId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{workoutDayId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Editar código, título e observações de uma divisão de treino",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Divisão de treino atualizada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da divisão, UUIDs ou cabeçalho inválidos.",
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
                                + " vínculo/usuário de aluno inativo ou dados fora das regras de"
                                + " domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutDayResponse> update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId,
            @Valid @RequestBody SaveWorkoutDayRequest request) {
        return ResponseEntity.ok(
                workoutDayService.update(
                        academyScope, workoutPlanId, workoutDayId, request.toCommand()));
    }

    @PatchMapping("/reorder")
    @RequireAcademyProfessional
    @Operation(
            summary = "Reordenar todas as divisões de treino de uma ficha",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Divisões de treino reordenadas."),
        @ApiResponse(
                responseCode = "400",
                description = "Lista de divisões, UUID ou cabeçalho inválidos.",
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
                description = "Ficha de treino não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada,"
                                + " vínculo/usuário inativo ou lista de divisões divergente.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<WorkoutDayResponse>> reorder(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @Valid @RequestBody ReorderWorkoutDaysRequest request) {
        return ResponseEntity.ok(
                workoutDayService.reorder(academyScope, workoutPlanId, request.toCommand()));
    }

    @DeleteMapping("/{workoutDayId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Remover divisão de treino sem exercícios vinculados",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Divisão de treino removida."),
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
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha arquivada,"
                                + " vínculo/usuário inativo ou divisão com exercícios vinculados.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @PathVariable UUID workoutDayId) {
        workoutDayService.delete(academyScope, workoutPlanId, workoutDayId);
        return ResponseEntity.noContent().build();
    }
}

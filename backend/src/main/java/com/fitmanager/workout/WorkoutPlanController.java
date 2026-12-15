package com.fitmanager.workout;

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
import java.util.List;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados de criação em rascunho, edição de metadados, liberação atômica e
 * consulta de Fichas de Treino vinculadas a alunos na academia autenticada (TRE-02, TRE-03 e
 * TRE-08).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Fichas de Treino",
        description =
                "Criação, edição de metadados, liberação ao aluno e consulta de Fichas de Treino"
                        + " vinculadas a alunos no escopo autenticado da academia.")
public class WorkoutPlanController {

    private final WorkoutPlanService workoutPlanService;

    public WorkoutPlanController(WorkoutPlanService workoutPlanService) {
        this.workoutPlanService =
                Objects.requireNonNull(
                        workoutPlanService, "workoutPlanService não pode ser nulo.");
    }

    @PostMapping("/students/{studentId}/workout-plans")
    @RequireAcademyProfessional
    @Operation(
            summary = "Criar ficha de treino em rascunho para um aluno",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ficha de treino em rascunho criada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da ficha, UUID do aluno ou cabeçalho inválidos.",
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
                                + " aluno inativo ou dados fora das regras de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutPlanResponse> create(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID studentId,
            @Valid @RequestBody SaveWorkoutPlanRequest request) {
        WorkoutPlanResponse created =
                workoutPlanService.create(
                        academyScope, actorId(authenticatedUser), studentId, request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/api/v1/workout-plans/{workoutPlanId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/workout-plans/{workoutPlanId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar uma ficha de treino por identificador",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Ficha de treino encontrada."),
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
    public ResponseEntity<WorkoutPlanResponse> getById(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId) {
        return ResponseEntity.ok(workoutPlanService.getById(academyScope, workoutPlanId));
    }

    @PutMapping("/workout-plans/{workoutPlanId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Definir título, objetivo, validade e observações de uma ficha de treino",
            description =
                    "Atualiza os metadados de ficha em rascunho (DRAFT) ou liberada (RELEASED),"
                            + " permitindo limpar objetivo, período e observações com null ou"
                            + " branco. Fichas arquivadas (ARCHIVED) não podem ser alteradas.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Metadados da ficha de treino atualizados."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da ficha, UUID ou cabeçalho inválidos.",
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
    public ResponseEntity<WorkoutPlanResponse> update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId,
            @Valid @RequestBody SaveWorkoutPlanRequest request) {
        return ResponseEntity.ok(
                workoutPlanService.update(academyScope, workoutPlanId, request.toCommand()));
    }

    @PatchMapping("/workout-plans/{workoutPlanId}/release")
    @RequireAcademyProfessional
    @Operation(
            summary = "Liberar ficha de treino em rascunho para o aluno",
            description =
                    "Transiciona uma ficha em rascunho (DRAFT) com ao menos uma divisão preenchida"
                            + " e vigência válida para RELEASED, arquivando automaticamente"
                            + " eventual ficha RELEASED anterior do mesmo aluno na mesma"
                            + " transação.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Ficha de treino liberada ao aluno."),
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
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, ficha já"
                                + " liberada/arquivada, ficha sem divisões ou com divisão vazia,"
                                + " vigência expirada ou vínculo/usuário/academia inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutPlanResponse> release(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID workoutPlanId) {
        return ResponseEntity.ok(workoutPlanService.release(academyScope, workoutPlanId));
    }

    @GetMapping("/students/{studentId}/workout-plans")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar histórico de fichas de treino de um aluno",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Fichas de treino do aluno listadas."),
        @ApiResponse(
                responseCode = "400",
                description = "UUID do aluno ou cabeçalho inválidos.",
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
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<WorkoutPlanResponse>> listByStudent(
            @Parameter(hidden = true) AcademyScope academyScope, @PathVariable UUID studentId) {
        return ResponseEntity.ok(workoutPlanService.listByStudent(academyScope, studentId));
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

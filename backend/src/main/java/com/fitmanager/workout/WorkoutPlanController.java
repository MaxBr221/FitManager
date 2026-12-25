package com.fitmanager.workout;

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
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados de criação em rascunho, edição de metadados, liberação atômica,
 * arquivamento preservando histórico, duplicação com linhagem, validação de ficha atual e consulta
 * filtrada de Fichas de Treino vinculadas a alunos na academia autenticada (TRE-02, TRE-03 e
 * TRE-08 a TRE-11).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Fichas de Treino",
        description =
                "Criação, edição de metadados, liberação ao aluno, arquivamento, duplicação,"
                        + " consulta da ficha atual vigente e histórico de Fichas de Treino no"
                        + " escopo autenticado da academia.")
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
        return ResponseEntity.created(workoutPlanLocation(created.id())).body(created);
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
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID workoutPlanId,
            @Valid @RequestBody SaveWorkoutPlanRequest request) {
        return ResponseEntity.ok(
                workoutPlanService.update(
                        academyScope,
                        actorId(authenticatedUser),
                        workoutPlanId,
                        request.toCommand()));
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
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID workoutPlanId) {
        return ResponseEntity.ok(
                workoutPlanService.release(
                        academyScope, actorId(authenticatedUser), workoutPlanId));
    }

    @PatchMapping("/workout-plans/{workoutPlanId}/archive")
    @RequireAcademyProfessional
    @Operation(
            summary = "Arquivar ficha de treino preservando o registro no histórico",
            description =
                    "Transiciona uma ficha em rascunho (DRAFT) ou liberada (RELEASED) para"
                            + " ARCHIVED de forma idempotente (mantendo archivedAt original se já"
                            + " arquivada), sem apagar a ficha nem suas divisões/exercícios e"
                            + " permitindo arquivar fichas antigas mesmo após desativação do"
                            + " aluno.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Ficha de treino arquivada (ou já arquivada idempotentemente)."),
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
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutPlanResponse> archive(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID workoutPlanId) {
        return ResponseEntity.ok(
                workoutPlanService.archive(
                        academyScope, actorId(authenticatedUser), workoutPlanId));
    }

    @PostMapping("/workout-plans/{workoutPlanId}/duplicate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Duplicar ficha de treino em rascunho para o mesmo aluno ou outro aluno",
            description =
                    "Cria uma nova ficha em rascunho (DRAFT) com sourcePlanId apontando para a"
                            + " ficha original, copiando todas as divisões e exercícios prescritos"
                            + " em lote. Corpo opcional permite selecionar targetStudentId e"
                            + " sobrescrever título, objetivo, observações e período (startsOn e"
                            + " endsOn iniciam nulos se omitidos).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ficha de treino duplicada em rascunho."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados de sobrescrita, UUID ou cabeçalho inválidos.",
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
                        "Ficha de origem ou aluno destino não encontrado na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id, aluno/usuário/academia"
                                + " destino inativos ou dados fora das regras de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutPlanResponse> duplicate(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID workoutPlanId,
            @Valid @RequestBody(required = false) DuplicateWorkoutPlanRequest request) {
        DuplicateWorkoutPlanCommand command =
                request != null ? request.toCommand() : DuplicateWorkoutPlanCommand.empty();
        WorkoutPlanResponse duplicated =
                workoutPlanService.duplicate(
                        academyScope, actorId(authenticatedUser), workoutPlanId, command);
        return ResponseEntity.created(workoutPlanLocation(duplicated.id())).body(duplicated);
    }

    @GetMapping("/students/{studentId}/workout-plans")
    @RequireAcademyProfessional
    @Operation(
            summary = "Listar e filtrar histórico de fichas de treino de um aluno",
            description =
                    "Lista todas as fichas de treino do aluno ordenadas por criação (DESC) ou"
                            + " filtradas por status (DRAFT, RELEASED ou ARCHIVED com ordenação"
                            + " por archivedAt DESC).",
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
                description = "UUID do aluno, parâmetro status ou cabeçalho inválidos.",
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
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Parameter(
                            description =
                                    "Filtra fichas pelo estado do ciclo de vida (DRAFT, RELEASED ou"
                                            + " ARCHIVED).")
                    @RequestParam(required = false)
                    WorkoutPlanStatus status) {
        return ResponseEntity.ok(
                workoutPlanService.listByStudent(academyScope, studentId, status));
    }

    @GetMapping("/students/{studentId}/workout-plans/current")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar a ficha de treino atual liberada e vigente de um aluno",
            description =
                    "Apresenta exclusivamente a ficha liberada (RELEASED) cuja vigência em UTC"
                            + " inclui a data atual. Retorna 204 No Content quando há somente"
                            + " rascunhos (DRAFT), histórico (ARCHIVED), ficha liberada fora da"
                            + " vigência ou nenhuma ficha.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Ficha de treino atual liberada e vigente retornada."),
        @ApiResponse(
                responseCode = "204",
                description = "Aluno não possui ficha de treino liberada vigente atual."),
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
    public ResponseEntity<WorkoutPlanResponse> getCurrentByStudent(
            @Parameter(hidden = true) AcademyScope academyScope, @PathVariable UUID studentId) {
        return toResponseEntity(workoutPlanService.getCurrentByStudent(academyScope, studentId));
    }

    @GetMapping("/students/me/workout-plan")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar a própria ficha de treino atual do aluno autenticado",
            description =
                    "Identifica o aluno autenticado na academia selecionada e apresenta"
                            + " exclusivamente a ficha liberada (RELEASED) vigente na data UTC"
                            + " atual, retornando 204 No Content quando não houver ficha atual"
                            + " liberada e vigente.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Ficha de treino atual do aluno retornada."),
        @ApiResponse(
                responseCode = "204",
                description = "Aluno ainda não possui ficha de treino liberada vigente atual."),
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
                        "Acesso restrito a aluno ativo na academia selecionada ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou vínculo/usuário/"
                                + "academia inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutPlanResponse> getOwnCurrentWorkoutPlan(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return toResponseEntity(
                workoutPlanService.getOwnCurrentWorkoutPlan(
                        academyScope, actorId(authenticatedUser)));
    }

    @GetMapping("/students/me/workout-plan/days")
    @RequireAcademyStudent
    @Operation(
            summary = "Listar as divisões de treino disponíveis na ficha atual do aluno",
            description =
                    "Retorna em ordem de posição as divisões (A, B, C etc.) da ficha liberada"
                            + " (RELEASED) vigente na data UTC atual com a contagem de exercícios"
                            + " prescritos, ou 204 No Content quando não houver ficha atual.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Divisões da ficha de treino atual retornadas."),
        @ApiResponse(
                responseCode = "204",
                description = "Aluno ainda não possui ficha de treino liberada vigente atual."),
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
                        "Acesso restrito a aluno ativo na academia selecionada ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou vínculo/usuário/"
                                + "academia inativos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<StudentWorkoutDayResponse>> getOwnCurrentWorkoutPlanDays(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return workoutPlanService
                .getOwnCurrentWorkoutPlanDays(academyScope, actorId(authenticatedUser))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private static ResponseEntity<WorkoutPlanResponse> toResponseEntity(
            Optional<WorkoutPlanResponse> response) {
        return response.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    private static URI workoutPlanLocation(UUID workoutPlanId) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/workout-plans/{workoutPlanId}")
                .buildAndExpand(workoutPlanId)
                .toUri();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

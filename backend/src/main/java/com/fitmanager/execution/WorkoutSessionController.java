package com.fitmanager.execution;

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
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados exclusivos do aluno para iniciar, consultar, concluir e cancelar Sessões
 * de Treino no escopo da academia selecionada (EVO-02, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-sessions")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Sessões de Treino",
        description =
                "Ciclo de vida das sessões de treino do aluno autenticado (início, consulta ativa,"
                        + " conclusão e cancelamento).")
public class WorkoutSessionController {

    private final WorkoutSessionService workoutSessionService;

    public WorkoutSessionController(WorkoutSessionService workoutSessionService) {
        this.workoutSessionService =
                Objects.requireNonNull(
                        workoutSessionService, "workoutSessionService não pode ser nulo.");
    }

    @PostMapping
    @RequireAcademyStudent
    @Operation(
            summary = "Iniciar uma nova sessão de treino do aluno autenticado",
            description =
                    "Quando workoutDayId é informado, exige ficha liberada (RELEASED) vigente na"
                            + " data UTC atual e copia os exercícios prescritos como snapshot"
                            + " imutável em estado PENDING. Quando o corpo ou workoutDayId é"
                            + " omitido, inicia uma sessão avulsa sem exercícios iniciais.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Sessão de treino iniciada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da sessão ou cabeçalho inválidos.",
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
                description = "Aluno ou divisão de treino não encontrada na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "O aluno já possui uma sessão de treino em andamento.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, ficha não liberada/fora da vigência ou"
                                + " dados fora das regras de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutSessionResponse> start(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody(required = false) StartWorkoutSessionRequest request) {
        StartWorkoutSessionCommand command =
                request == null ? new StartWorkoutSessionCommand(null, null) : request.toCommand();
        WorkoutSessionResponse created =
                workoutSessionService.start(academyScope, actorId(authenticatedUser), command);
        return ResponseEntity.created(sessionLocation(created.id())).body(created);
    }

    @GetMapping("/active")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar a sessão de treino em andamento do aluno autenticado",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão de treino em andamento."),
        @ApiResponse(responseCode = "204", description = "Nenhuma sessão em andamento."),
        @ApiResponse(
                responseCode = "400",
                description = "Cabeçalho X-Academy-Id inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a aluno ativo na academia selecionada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<WorkoutSessionResponse> getActive(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return workoutSessionService
                .getActive(academyScope, actorId(authenticatedUser))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{sessionId}")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar uma sessão de treino própria por identificador",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão de treino retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "UUID da sessão ou cabeçalho inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a aluno ativo na academia selecionada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Sessão não encontrada para o aluno na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutSessionResponse getById(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId) {
        return workoutSessionService.getById(academyScope, actorId(authenticatedUser), sessionId);
    }

    @PatchMapping("/{sessionId}/complete")
    @RequireAcademyStudent
    @Operation(
            summary = "Concluir uma sessão de treino em andamento do aluno autenticado",
            description =
                    "Encerra a sessão em estado COMPLETED. Corpo ou campo notes omitido/nulo"
                            + " preserva as observações existentes; string em branco limpa"
                            + " explicitamente as observações. Sessões já encerradas são"
                            + " imutáveis (422).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão concluída."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da conclusão ou UUID inválidos.",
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
                description = "Aluno ou sessão não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Sessão já encerrada (imutável no MVP) ou observações fora das regras de"
                                + " domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutSessionResponse complete(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @Valid @RequestBody(required = false) CloseWorkoutSessionRequest request) {
        return workoutSessionService.complete(
                academyScope,
                actorId(authenticatedUser),
                sessionId,
                request == null ? null : request.toCommand());
    }

    @PatchMapping("/{sessionId}/cancel")
    @RequireAcademyStudent
    @Operation(
            summary = "Cancelar uma sessão de treino em andamento do aluno autenticado",
            description =
                    "Encerra a sessão em estado CANCELLED. Corpo ou campo notes omitido/nulo"
                            + " preserva as observações existentes; string em branco limpa"
                            + " explicitamente as observações. Sessões já encerradas são"
                            + " imutáveis (422).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão cancelada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do cancelamento ou UUID inválidos.",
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
                description = "Aluno ou sessão não encontrada na academia informada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Sessão já encerrada (imutável no MVP) ou observações fora das regras de"
                                + " domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public WorkoutSessionResponse cancel(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @Valid @RequestBody(required = false) CloseWorkoutSessionRequest request) {
        return workoutSessionService.cancel(
                academyScope,
                actorId(authenticatedUser),
                sessionId,
                request == null ? null : request.toCommand());
    }

    private static URI sessionLocation(UUID sessionId) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/workout-sessions/{sessionId}")
                .buildAndExpand(sessionId)
                .toUri();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados exclusivos do aluno para registrar, editar e remover Séries Executadas de
 * um Exercício Executado em uma sessão em andamento (EVO-03, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-sessions/{sessionId}/exercises/{executedExerciseId}/sets")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Séries Executadas",
        description =
                "Registro, atualização e remoção de séries realizadas dentro de um exercício"
                        + " executado em uma sessão em andamento do aluno.")
public class ExecutedSetController {

    private final ExecutedSetService executedSetService;

    public ExecutedSetController(ExecutedSetService executedSetService) {
        this.executedSetService =
                Objects.requireNonNull(executedSetService, "executedSetService não pode ser nulo.");
    }

    @PostMapping
    @RequireAcademyStudent
    @Operation(
            summary = "Registrar uma nova série executada",
            description =
                    "Adiciona uma nova série com numeração contígua (setNumber) ao final do"
                            + " exercício executado, sem alterar automaticamente o status do"
                            + " exercício.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Série executada registrada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da série, UUID ou cabeçalho inválidos.",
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
                description = "Aluno, sessão ou exercício executado não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, sessão encerrada ou dados fora das regras"
                                + " de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ExecutedSetResponse> add(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @PathVariable UUID executedExerciseId,
            @Valid @RequestBody SaveExecutedSetRequest request) {
        ExecutedSetResponse created =
                executedSetService.add(
                        academyScope,
                        actorId(authenticatedUser),
                        sessionId,
                        executedExerciseId,
                        request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path(
                                "/api/v1/workout-sessions/{sessionId}/exercises/"
                                        + "{executedExerciseId}/sets/{setId}")
                        .buildAndExpand(sessionId, executedExerciseId, created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{setId}")
    @RequireAcademyStudent
    @Operation(
            summary = "Atualizar uma série executada",
            description =
                    "Substitui integralmente os dados da série (campos opcionais omitidos/nulos"
                            + " sobrescrevem os valores atuais com null/false).",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Série executada atualizada."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da série, UUID ou cabeçalho inválidos.",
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
                description = "Aluno, sessão, exercício executado ou série não encontrada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, sessão encerrada ou dados fora das regras"
                                + " de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExecutedSetResponse update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @PathVariable UUID executedExerciseId,
            @PathVariable UUID setId,
            @Valid @RequestBody SaveExecutedSetRequest request) {
        return executedSetService.update(
                academyScope,
                actorId(authenticatedUser),
                sessionId,
                executedExerciseId,
                setId,
                request.toCommand());
    }

    @DeleteMapping("/{setId}")
    @RequireAcademyStudent
    @Operation(
            summary = "Remover uma série executada",
            description =
                    "Remove a série e recompacta a numeração (setNumber) das séries restantes.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Série executada removida."),
        @ApiResponse(
                responseCode = "400",
                description = "UUID ou cabeçalho inválido.",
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
                description = "Aluno, sessão, exercício executado ou série não encontrada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo ou sessão encerrada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @PathVariable UUID executedExerciseId,
            @PathVariable UUID setId) {
        executedSetService.delete(
                academyScope, actorId(authenticatedUser), sessionId, executedExerciseId, setId);
        return ResponseEntity.noContent().build();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

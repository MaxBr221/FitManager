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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints autenticados exclusivos do aluno para adicionar exercícios avulsos, atualizar
 * status/observações e remover exercícios avulsos em uma sessão em andamento (EVO-03, ADR-0001).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/workout-sessions/{sessionId}/exercises")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Exercícios Executados",
        description =
                "Registro de exercícios avulsos, status de execução e observações dentro de uma"
                        + " sessão de treino em andamento do aluno.")
public class ExecutedExerciseController {

    private final ExecutedExerciseService executedExerciseService;

    public ExecutedExerciseController(ExecutedExerciseService executedExerciseService) {
        this.executedExerciseService =
                Objects.requireNonNull(
                        executedExerciseService, "executedExerciseService não pode ser nulo.");
    }

    @PostMapping
    @RequireAcademyStudent
    @Operation(
            summary = "Adicionar exercício avulso em uma sessão em andamento",
            description =
                    "Adiciona ao final da sessão um exercício ativo visível no catálogo da academia"
                            + " (global ou personalizado), sem dados de prescrição.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Exercício avulso adicionado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do exercício, UUID ou cabeçalho inválidos.",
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
                description = "Aluno, sessão ou exercício não encontrado na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, sessão encerrada, exercício inativo ou"
                                + " dados inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ExecutedExerciseResponse> add(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AddExecutedExerciseRequest request) {
        ExecutedExerciseResponse created =
                executedExerciseService.add(
                        academyScope, actorId(authenticatedUser), sessionId, request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/api/v1/workout-sessions/{sessionId}/exercises/{executedExerciseId}")
                        .buildAndExpand(sessionId, created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{executedExerciseId}")
    @RequireAcademyStudent
    @Operation(
            summary = "Atualizar status e/ou observações de um exercício executado",
            description =
                    "Campos omitidos/nulos preservam o valor atual; notes em branco limpa"
                            + " explicitamente as observações. Transições de status são explícitas"
                            + " e independentes das séries.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício executado atualizado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados de atualização, UUID ou cabeçalho inválidos.",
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
                        "Contexto multi-academia ambíguo, sessão encerrada ou observações fora das"
                                + " regras de domínio.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExecutedExerciseResponse update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @PathVariable UUID executedExerciseId,
            @Valid @RequestBody UpdateExecutedExerciseRequest request) {
        return executedExerciseService.update(
                academyScope,
                actorId(authenticatedUser),
                sessionId,
                executedExerciseId,
                request.toCommand());
    }

    @DeleteMapping("/{executedExerciseId}")
    @RequireAcademyStudent
    @Operation(
            summary = "Remover exercício avulso de uma sessão em andamento",
            description =
                    "Remove um exercício avulso e suas séries, recompactando as posições"
                            + " restantes. Exercícios originados de prescrição retornam 422 e devem"
                            + " ser marcados como SKIPPED.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Exercício avulso removido."),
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
                description = "Aluno, sessão ou exercício executado não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo, sessão encerrada ou tentativa de remover"
                                + " exercício prescrito.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID sessionId,
            @PathVariable UUID executedExerciseId) {
        executedExerciseService.delete(
                academyScope, actorId(authenticatedUser), sessionId, executedExerciseId);
        return ResponseEntity.noContent().build();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

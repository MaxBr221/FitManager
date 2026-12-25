package com.fitmanager.notification;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyMember;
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
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints autenticados para gestão de lembretes semanais configuráveis (NOT-04). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/reminders")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Lembretes",
        description =
                "Configuração de lembretes semanais do usuário autenticado no escopo da academia.")
public class ReminderController {

    private final ReminderService reminderService;

    public ReminderController(ReminderService reminderService) {
        this.reminderService =
                Objects.requireNonNull(reminderService, "reminderService não pode ser nulo.");
    }

    @GetMapping
    @RequireAcademyMember
    @Operation(
            summary = "Listar lembretes do usuário autenticado",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lista de lembretes."),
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
                description = "Acesso restrito a membro ativo da academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<ReminderResponse>> list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(reminderService.list(academyScope, actorId(authenticatedUser)));
    }

    @PostMapping
    @RequireAcademyMember
    @Operation(
            summary = "Criar lembrete semanal configurável",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Lembrete criado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a membro ativo da academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Limite de lembretes ou contexto multi-academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ReminderResponse> create(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody SaveReminderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reminderService.create(academyScope, actorId(authenticatedUser), request));
    }

    @PutMapping("/{reminderId}")
    @RequireAcademyMember
    @Operation(
            summary = "Atualizar lembrete semanal configurável",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lembrete atualizado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados ou identificador inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a membro ativo da academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Lembrete não encontrado para o usuário e academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ReminderResponse> update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID reminderId,
            @Valid @RequestBody SaveReminderRequest request) {
        return ResponseEntity.ok(
                reminderService.update(
                        academyScope, actorId(authenticatedUser), reminderId, request));
    }

    @PatchMapping("/{reminderId}/toggle")
    @RequireAcademyMember
    @Operation(
            summary = "Ativar ou pausar um lembrete",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Estado do lembrete atualizado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados ou identificador inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a membro ativo da academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Lembrete não encontrado para o usuário e academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ReminderResponse> toggle(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID reminderId,
            @Valid @RequestBody ToggleReminderRequest request) {
        return ResponseEntity.ok(
                reminderService.toggle(
                        academyScope,
                        actorId(authenticatedUser),
                        reminderId,
                        Boolean.TRUE.equals(request.enabled())));
    }

    @DeleteMapping("/{reminderId}")
    @RequireAcademyMember
    @Operation(
            summary = "Excluir um lembrete configurável",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Lembrete excluído."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a membro ativo da academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Lembrete não encontrado para o usuário e academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID reminderId) {
        reminderService.delete(academyScope, actorId(authenticatedUser), reminderId);
        return ResponseEntity.noContent().build();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

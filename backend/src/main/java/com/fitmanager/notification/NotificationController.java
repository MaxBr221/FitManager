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
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints autenticados da caixa de entrada interna de notificações do membro (NOT-02). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/notifications")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Notificações",
        description =
                "Consulta e leitura de notificações internas do usuário autenticado no escopo da"
                        + " academia.")
public class NotificationController {

    private final NotificationInboxService inboxService;

    public NotificationController(NotificationInboxService inboxService) {
        this.inboxService =
                Objects.requireNonNull(inboxService, "inboxService não pode ser nulo.");
    }

    @GetMapping
    @RequireAcademyMember
    @Operation(
            summary = "Listar notificações internas do usuário autenticado",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de notificações."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de paginação ou cabeçalho inválidos.",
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
    public ResponseEntity<NotificationPageResponse> list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(
                inboxService.list(
                        academyScope, actorId(authenticatedUser), unreadOnly, page, size));
    }

    @GetMapping("/unread-count")
    @RequireAcademyMember
    @Operation(
            summary = "Consultar contagem de notificações não lidas",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Contagem de notificações não lidas."),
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
    public ResponseEntity<UnreadNotificationsCountResponse> countUnread(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(
                inboxService.countUnread(academyScope, actorId(authenticatedUser)));
    }

    @PatchMapping("/{notificationId}/read")
    @RequireAcademyMember
    @Operation(
            summary = "Marcar uma notificação interna como lida (idempotente)",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Notificação marcada como lida."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválido.",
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
                description = "Notificação não encontrada para o usuário e academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<NotificationResponse> markAsRead(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID notificationId) {
        return ResponseEntity.ok(
                inboxService.markAsRead(academyScope, actorId(authenticatedUser), notificationId));
    }

    @PatchMapping("/read-all")
    @RequireAcademyMember
    @Operation(
            summary = "Marcar todas as notificações não lidas do usuário como lidas",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Notificações marcadas como lidas."),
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
    public ResponseEntity<Void> markAllAsRead(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        inboxService.markAllAsRead(academyScope, actorId(authenticatedUser));
        return ResponseEntity.noContent().build();
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

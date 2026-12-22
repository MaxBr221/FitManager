package com.fitmanager.identity;

import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de troca autenticada e recuperação de senha por token SHA-256 (AUT-10). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/auth")
@Tag(
        name = "Autenticação e Acesso",
        description = "Fluxos de troca autenticada e recuperação de senha.")
public class PasswordManagementController {

    private final PasswordManagementService passwordManagementService;

    public PasswordManagementController(PasswordManagementService passwordManagementService) {
        this.passwordManagementService =
                Objects.requireNonNull(
                        passwordManagementService,
                        "passwordManagementService não pode ser nulo.");
    }

    @PostMapping("/change-password")
    @Operation(
            summary = "Alterar a senha da própria conta autenticada",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Senha alterada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da requisição inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Senha atual incorreta, nova senha igual à atual ou fora da política.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> changePassword(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody ChangePasswordRequest request) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        passwordManagementService.changePassword(
                principal.getUserId(), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password-reset/request")
    @Operation(
            summary = "Solicitar recuperação de senha (resposta neutra anti-enumeração)",
            description =
                    "Sempre retorna 202 Accepted com mensagem neutra. Contas ativas recebem"
                            + " token temporário via porta PasswordResetTokenDelivery.")
    @ApiResponses({
        @ApiResponse(responseCode = "202", description = "Solicitação aceita."),
        @ApiResponse(
                responseCode = "400",
                description = "E-mail ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<PasswordResetRequestedResponse> requestReset(
            @Valid @RequestBody RequestPasswordResetRequest request) {
        passwordManagementService.requestPasswordReset(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(PasswordResetRequestedResponse.neutral());
    }

    @PostMapping("/password-reset/confirm")
    @Operation(summary = "Confirmar redefinição de senha usando token temporário de uso único")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Senha redefinida com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da requisição inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Token inválido/expirado ou nova senha fora da política.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> confirmReset(
            @Valid @RequestBody ConfirmPasswordResetRequest request) {
        passwordManagementService.confirmPasswordReset(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}

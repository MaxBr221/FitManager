package com.fitmanager.identity;

import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtAuthenticatedUserToken;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints autenticados de logout individual ({@code jti}) e global ({@code token_version}). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/auth")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Autenticação e Acesso",
        description = "Logout individual e revogação global de sessões JWT (AUT-11).")
public class TokenRevocationController {

    private final TokenRevocationService tokenRevocationService;

    public TokenRevocationController(TokenRevocationService tokenRevocationService) {
        this.tokenRevocationService =
                Objects.requireNonNull(
                        tokenRevocationService, "tokenRevocationService não pode ser nulo.");
    }

    @PostMapping("/logout")
    @Operation(summary = "Encerrar a sessão atual revogando o token JWT informado (idempotente)")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Sessão atual encerrada."),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido, expirado ou já revogado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) Authentication authentication) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        if (!(authentication instanceof JwtAuthenticatedUserToken jwtAuth)) {
            throw new UnauthorizedException("Token de autenticação ausente ou inválido.");
        }
        Jwt jwt = jwtAuth.getToken();
        tokenRevocationService.revokeToken(principal.getUserId(), jwt.getId(), jwt.getExpiresAt());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    @Operation(
            summary = "Encerrar todas as sessões ativas do usuário incrementando token_version")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Todas as sessões foram revogadas."),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido, expirado ou já revogado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> logoutAll(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        tokenRevocationService.revokeAllForUser(principal.getUserId());
        return ResponseEntity.noContent().build();
    }
}

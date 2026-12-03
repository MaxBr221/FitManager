package com.fitmanager.identity;

import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de ativação de acesso, autenticação JWT e consulta da sessão atual. */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/auth")
@Tag(
        name = "Autenticação e Acesso",
        description = "Fluxos de ativação de acesso, login JWT e consulta da identidade atual.")
public class AuthController {

    private final AccessActivationService accessActivationService;
    private final AuthLoginService authLoginService;

    public AuthController(
            AccessActivationService accessActivationService, AuthLoginService authLoginService) {
        this.accessActivationService = accessActivationService;
        this.authLoginService = authLoginService;
    }

    @PostMapping("/activate")
    @Operation(summary = "Ativar conta pendente definindo senha a partir do token de convite")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conta ativada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados da requisição inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Token de ativação inválido ou expirado, ou senha fora da política.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ActivationResponse activate(@Valid @RequestBody ActivateAccessRequest request) {
        ActivationResult result =
                accessActivationService.activate(request.token(), request.password());
        return ActivationResponse.from(result);
    }

    @PostMapping("/login")
    @Operation(summary = "Autenticar usuário com e-mail e senha emitindo token Bearer JWT")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Autenticação realizada com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados de login ausentes ou inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "E-mail, senha ou estado da conta inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = authLoginService.login(request.email(), request.password());
        return LoginResponse.from(result);
    }

    @GetMapping("/me")
    @Operation(
            summary = "Consultar identidade e vínculos ativos do usuário autenticado",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Identidade autenticada retornada."),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido, expirado ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AuthenticatedUserResponse me(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null) {
            throw new UnauthorizedException("Token de autenticação ausente ou inválido.");
        }
        return AuthenticatedUserResponse.from(authenticatedUser);
    }
}

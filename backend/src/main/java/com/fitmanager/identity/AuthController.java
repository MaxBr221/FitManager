package com.fitmanager.identity;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints públicos de ativação inicial de acesso por convite. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação e Acesso", description = "Fluxos de ativação inicial de acesso.")
public class AuthController {

    private final AccessActivationService accessActivationService;

    public AuthController(AccessActivationService accessActivationService) {
        this.accessActivationService = accessActivationService;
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
}

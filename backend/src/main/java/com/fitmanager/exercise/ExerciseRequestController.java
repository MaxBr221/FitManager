package com.fitmanager.exercise;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequireAcademyStudent;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints de solicitações de inclusão ou substituição de exercício pelo aluno e análise pelo
 * profissional (EXE-09).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Solicitações de Exercício",
        description =
                "Envio pelo aluno e aprovação/recusa pelo profissional sem mutação automática de"
                        + " fichas (EXE-09).")
public class ExerciseRequestController {

    private final ExerciseRequestService requestService;

    public ExerciseRequestController(ExerciseRequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping("/api/v1/students/me/exercise-requests")
    @RequireAcademyStudent
    @Operation(summary = "Enviar nova solicitação de inclusão ou alteração de exercício")
    public ResponseEntity<ExerciseRequestResponse> createOwn(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @Valid @RequestBody CreateExerciseRequestBody body) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        ExerciseRequestResponse created =
                requestService.createOwn(principal.getUserId(), scope, body);
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/api/v1/students/me/exercise-requests")
    @RequireAcademyStudent
    @Operation(summary = "Listar solicitações de exercício enviadas pelo aluno autenticado")
    public List<ExerciseRequestResponse> listOwn(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @RequestParam(required = false) ExerciseRequestStatus status) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return requestService.listOwn(principal.getUserId(), scope, status);
    }

    @GetMapping("/api/v1/exercise-requests")
    @RequireAcademyProfessional
    @Operation(summary = "Listar solicitações de exercício da academia para análise profissional")
    public List<ExerciseRequestResponse> listForAcademy(
            @Parameter(hidden = true) AcademyScope scope,
            @RequestParam(required = false) ExerciseRequestStatus status) {
        return requestService.listForAcademy(scope, status);
    }

    @PatchMapping("/api/v1/exercise-requests/{requestId}/review")
    @RequireAcademyProfessional
    @Operation(summary = "Aprovar ou recusar uma solicitação de exercício pendente")
    public ExerciseRequestResponse review(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID requestId,
            @Valid @RequestBody ReviewExerciseRequestBody body) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return requestService.review(scope, principal.getUserId(), requestId, body);
    }
}

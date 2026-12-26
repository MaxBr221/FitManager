package com.fitmanager.assistant;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Fluxo de geração pendente e aprovação humana explícita de Sugestões Assistidas (IA-05). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Assistente Analítico",
        description = "Resumos, tendências e sugestões determinísticas a custo zero (IA-01..IA-06).")
public class AssistantSuggestionWorkflowController {

    private final AssistantSuggestionWorkflowService workflowService;

    public AssistantSuggestionWorkflowController(
            AssistantSuggestionWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @PostMapping("/api/v1/students/{studentId}/assistant/suggestions/generate")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireAcademyProfessional
    @Operation(
            summary =
                    "Gerar e persistir sugestões pendentes de revisão humana (sem mutar fichas)")
    public List<AssistantSuggestionRecordResponse> generate(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID studentId,
            @RequestParam(required = false) Integer windowDays) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return workflowService.generateAndSavePending(
                scope, principal.getUserId(), studentId, windowDays);
    }

    @PatchMapping("/api/v1/assistant/suggestions/{suggestionId}/decision")
    @RequireAcademyProfessional
    @Operation(summary = "Registrar aprovação ou recusa explícita de uma sugestão pendente")
    public AssistantSuggestionRecordResponse decide(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID suggestionId,
            @Valid @RequestBody DecideAssistantSuggestionRequest body) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return workflowService.decide(scope, principal.getUserId(), suggestionId, body);
    }
}

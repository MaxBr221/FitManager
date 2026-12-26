package com.fitmanager.assistant;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequireAcademyStudent;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de resumo factual e determinístico do histórico de treinos e avaliações (IA-02). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Assistente Analítico",
        description = "Resumos, tendências e sugestões determinísticas a custo zero (IA-01..IA-06).")
public class AssistantHistoryController {

    private final AssistantHistorySummaryService summaryService;

    public AssistantHistoryController(AssistantHistorySummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping("/api/v1/students/{studentId}/assistant/summary")
    @RequireAcademyProfessional
    @Operation(summary = "Obter resumo factual do histórico de um aluno da academia")
    public StudentHistorySummaryResponse summarizeForProfessional(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID studentId,
            @RequestParam(required = false) Integer windowDays) {
        return summaryService.summarizeForProfessional(scope, studentId, windowDays);
    }

    @GetMapping("/api/v1/students/me/assistant/summary")
    @RequireAcademyStudent
    @Operation(summary = "Obter resumo factual do próprio histórico (sem observações privadas)")
    public StudentHistorySummaryResponse summarizeOwn(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @RequestParam(required = false) Integer windowDays) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        return summaryService.summarizeForOwnStudent(principal.getUserId(), scope, windowDays);
    }
}

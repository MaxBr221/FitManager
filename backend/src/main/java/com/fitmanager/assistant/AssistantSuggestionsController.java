package com.fitmanager.assistant;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.RequireAcademyProfessional;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint exclusivo do profissional para pontos sugeridos de avaliação humana (IA-04). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Assistente Analítico",
        description = "Resumos, tendências e sugestões determinísticas a custo zero (IA-01..IA-06).")
public class AssistantSuggestionsController {

    private final AssistantSuggestionsService suggestionsService;

    public AssistantSuggestionsController(AssistantSuggestionsService suggestionsService) {
        this.suggestionsService = suggestionsService;
    }

    @GetMapping("/api/v1/students/{studentId}/assistant/suggestions")
    @RequireAcademyProfessional
    @Operation(summary = "Sugerir pontos objetivos para avaliação humana de um aluno")
    public StudentReviewSuggestionsResponse suggestForProfessional(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID studentId,
            @RequestParam(required = false) Integer windowDays) {
        return suggestionsService.suggestForProfessional(scope, studentId, windowDays);
    }
}

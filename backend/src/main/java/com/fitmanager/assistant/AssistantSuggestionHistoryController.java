package com.fitmanager.assistant;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.RequireAcademyProfessional;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consultas auditáveis do registro histórico de sugestões e decisões humanas (IA-06). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Assistente Analítico",
        description = "Resumos, tendências e sugestões determinísticas a custo zero (IA-01..IA-06).")
public class AssistantSuggestionHistoryController {

    private final AssistantSuggestionQueryService queryService;

    public AssistantSuggestionHistoryController(AssistantSuggestionQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/api/v1/assistant/suggestions")
    @RequireAcademyProfessional
    @Operation(summary = "Listar sugestões assistidas registradas na academia")
    public List<AssistantSuggestionRecordResponse> listForAcademy(
            @Parameter(hidden = true) AcademyScope scope,
            @RequestParam(required = false) AssistantSuggestionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queryService.listForAcademy(scope, status, page, size);
    }

    @GetMapping("/api/v1/students/{studentId}/assistant/suggestions/history")
    @RequireAcademyProfessional
    @Operation(summary = "Listar histórico de sugestões assistidas de um aluno")
    public List<AssistantSuggestionRecordResponse> listForStudent(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID studentId,
            @RequestParam(required = false) AssistantSuggestionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queryService.listForStudent(scope, studentId, status, page, size);
    }

    @GetMapping("/api/v1/assistant/suggestions/{suggestionId}/events")
    @RequireAcademyProfessional
    @Operation(summary = "Consultar trilha de eventos de uma sugestão assistida")
    public List<AssistantSuggestionEventResponse> listEventsForSuggestion(
            @Parameter(hidden = true) AcademyScope scope, @PathVariable UUID suggestionId) {
        return queryService.listEventsForSuggestion(scope, suggestionId);
    }

    @GetMapping("/api/v1/students/{studentId}/assistant/events")
    @RequireAcademyProfessional
    @Operation(summary = "Consultar trilha de sugestões e decisões de um aluno")
    public List<AssistantSuggestionEventResponse> listEventsForStudent(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID studentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return queryService.listEventsForStudent(scope, studentId, page, size);
    }
}

package com.fitmanager.exercise;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.RequireAcademyMember;
import com.fitmanager.security.RequireAcademyProfessional;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Consulta, pesquisa paginada, gestão e ciclo de vida de Exercícios Personalizados da academia
 * autenticada (EXE-05, EXE-06 e EXE-07).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/exercises")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Exercícios",
        description =
                "Consulta do catálogo visível e gestão de Exercícios Personalizados no escopo"
                        + " autenticado da academia.")
public class ExerciseController {

    private final ExerciseCatalogService exerciseCatalogService;
    private final CustomExerciseService customExerciseService;

    public ExerciseController(
            ExerciseCatalogService exerciseCatalogService,
            CustomExerciseService customExerciseService) {
        this.exerciseCatalogService =
                Objects.requireNonNull(
                        exerciseCatalogService, "exerciseCatalogService não pode ser nulo.");
        this.customExerciseService =
                Objects.requireNonNull(
                        customExerciseService, "customExerciseService não pode ser nulo.");
    }

    @PostMapping
    @RequireAcademyProfessional
    @Operation(
            summary = "Cadastrar um novo exercício personalizado na academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Exercício personalizado cadastrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do exercício ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia ou academia desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Já existe um exercício personalizado com este nome nesta academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou regra de domínio"
                                + " violada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ExerciseResponse> createCustom(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Valid @RequestBody SaveCustomExerciseRequest request) {
        ExerciseResponse created =
                customExerciseService.create(academyScope, request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{exerciseId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{exerciseId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Atualizar um exercício personalizado da academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício personalizado atualizado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do exercício, identificador ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo, academia desativada ou tentativa de"
                                + " alterar exercício padrão global.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description =
                        "Exercício inexistente ou personalizado de outra academia (ADR-0001).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Já existe um exercício personalizado com este nome nesta academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Contexto multi-academia ambíguo sem X-Academy-Id ou regra de domínio"
                                + " violada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExerciseResponse updateCustom(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "UUID do exercício personalizado.") @PathVariable UUID exerciseId,
            @Valid @RequestBody SaveCustomExerciseRequest request) {
        return customExerciseService.update(academyScope, exerciseId, request.toCommand());
    }

    @PatchMapping("/{exerciseId}/deactivate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Desativar logicamente um exercício personalizado preservando histórico",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício personalizado desativado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador de exercício ou cabeçalho inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo, academia desativada ou tentativa de"
                                + " alterar exercício padrão global.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description =
                        "Exercício inexistente ou personalizado de outra academia (ADR-0001).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExerciseResponse deactivateCustom(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "UUID do exercício personalizado.") @PathVariable
                    UUID exerciseId) {
        return customExerciseService.deactivate(academyScope, exerciseId);
    }

    @PatchMapping("/{exerciseId}/reactivate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Reativar um exercício personalizado desativado da academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício personalizado reativado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador de exercício ou cabeçalho inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo, academia desativada ou tentativa de"
                                + " alterar exercício padrão global.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description =
                        "Exercício inexistente ou personalizado de outra academia (ADR-0001).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExerciseResponse reactivateCustom(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "UUID do exercício personalizado.") @PathVariable
                    UUID exerciseId) {
        return customExerciseService.reactivate(academyScope, exerciseId);
    }

    @GetMapping
    @RequireAcademyMember
    @Operation(
            summary = "Listar e pesquisar exercícios ativos no catálogo da academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o membro possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de exercícios ativos retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de pesquisa, paginação ou cabeçalho inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Usuário sem vínculo ativo de membro na academia alvo ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExercisePageResponse searchCatalog(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "Termo de busca parcial case-insensitive por nome (máx 120).")
                    @RequestParam(required = false)
                    @Size(
                            max = ExerciseCatalogQuery.MAX_QUERY_LENGTH,
                            message = "Parâmetro de busca 'q' deve ter no máximo 120 caracteres.")
                    String q,
            @Parameter(description = "Filtro exato por grupo muscular.")
                    @RequestParam(required = false)
                    MuscleGroup muscleGroup,
            @Parameter(description = "Filtro exato por equipamento.")
                    @RequestParam(required = false)
                    Equipment equipment,
            @Parameter(description = "Filtro por origem (ALL, GLOBAL ou CUSTOM). Padrão ALL.")
                    @RequestParam(defaultValue = "ALL")
                    ExerciseOriginFilter origin,
            @Parameter(description = "Índice da página (0-based).")
                    @RequestParam(defaultValue = "0")
                    @Min(value = 0, message = "Parâmetro 'page' não pode ser negativo.")
                    int page,
            @Parameter(description = "Tamanho da página (1 a 100).")
                    @RequestParam(defaultValue = "20")
                    @Min(value = 1, message = "Parâmetro 'size' deve estar entre 1 e 100.")
                    @Max(
                            value = ExerciseCatalogQuery.MAX_PAGE_SIZE,
                            message = "Parâmetro 'size' deve estar entre 1 e 100.")
                    int size) {
        ExerciseCatalogQuery query =
                new ExerciseCatalogQuery(q, muscleGroup, equipment, origin, page, size);
        return exerciseCatalogService.searchCatalog(academyScope, query);
    }

    @GetMapping("/{exerciseId}")
    @RequireAcademyMember
    @Operation(
            summary = "Consultar exercício visível da academia por ID",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o membro possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício encontrado no escopo."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador de exercício ou cabeçalho inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Usuário sem vínculo ativo de membro na academia alvo ou academia"
                                + " desativada.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description =
                        "Exercício inexistente ou personalizado de outra academia (ADR-0001).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Contexto multi-academia ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ExerciseResponse getById(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "UUID do exercício.") @PathVariable UUID exerciseId) {
        return exerciseCatalogService.getById(academyScope, exerciseId);
    }
}

package com.fitmanager.exercise;

import com.fitmanager.security.RequirePlatformAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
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
 * Curadoria, vídeo demonstrativo e ciclo de vida da biblioteca padrão global de exercícios
 * reservada ao Administrador da Plataforma (EXE-02, EXE-03, EXE-04 e EXE-07).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@RequestMapping("/api/v1/admin/exercises")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração da Biblioteca Padrão",
        description =
                "Cadastro, consulta e atualização de Exercícios Padrão compartilhados pelo"
                        + " Administrador da Plataforma.")
public class AdminExerciseController {

    private final StandardExerciseService standardExerciseService;

    public AdminExerciseController(StandardExerciseService standardExerciseService) {
        this.standardExerciseService = standardExerciseService;
    }

    @PostMapping
    @Operation(summary = "Cadastrar um novo exercício padrão na biblioteca global")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Exercício padrão cadastrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do exercício inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Já existe um exercício padrão com este nome.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Regra de domínio violada (ex.: URL de vídeo inválida).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<StandardExerciseResponse> create(
            @Valid @RequestBody SaveStandardExerciseRequest request) {
        StandardExerciseResponse created = standardExerciseService.create(request.toCommand());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{exerciseId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Listar exercícios padrão da biblioteca global")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lista de exercícios padrão retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetro de filtro 'active' inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<StandardExerciseResponse> list(@RequestParam(required = false) Boolean active) {
        return standardExerciseService.list(active);
    }

    @GetMapping("/{exerciseId}")
    @Operation(summary = "Consultar exercício padrão por identificador")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício padrão encontrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador do exercício inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Exercício padrão não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StandardExerciseResponse getById(@PathVariable UUID exerciseId) {
        return standardExerciseService.getById(exerciseId);
    }

    @PutMapping("/{exerciseId}")
    @Operation(summary = "Atualizar dados de um exercício padrão")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício padrão atualizado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou dados do exercício inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Exercício padrão não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Já existe um exercício padrão com este nome.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Regra de domínio violada (ex.: URL de vídeo inválida).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StandardExerciseResponse update(
            @PathVariable UUID exerciseId,
            @Valid @RequestBody SaveStandardExerciseRequest request) {
        return standardExerciseService.update(exerciseId, request.toCommand());
    }

    @PatchMapping("/{exerciseId}/video")
    @Operation(summary = "Definir, atualizar ou remover a URL de vídeo demonstrativo de um exercício padrão")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "URL de vídeo atualizada."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou tamanho da URL inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Exercício padrão não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "URL fora da política de provedores confiáveis (YouTube/Vimeo).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StandardExerciseResponse updateVideo(
            @PathVariable UUID exerciseId,
            @Valid @RequestBody UpdateExerciseVideoRequest request) {
        return standardExerciseService.updateVideo(exerciseId, request.toCommand());
    }

    @PatchMapping("/{exerciseId}/deactivate")
    @Operation(summary = "Desativar logicamente um exercício padrão da biblioteca global")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício padrão desativado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador do exercício inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Exercício padrão não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StandardExerciseResponse deactivate(@PathVariable UUID exerciseId) {
        return standardExerciseService.deactivate(exerciseId);
    }

    @PatchMapping("/{exerciseId}/reactivate")
    @Operation(summary = "Reativar um exercício padrão desativado na biblioteca global")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício padrão reativado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador do exercício inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Acesso restrito a administrador da plataforma.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Exercício padrão não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StandardExerciseResponse reactivate(@PathVariable UUID exerciseId) {
        return standardExerciseService.reactivate(exerciseId);
    }
}

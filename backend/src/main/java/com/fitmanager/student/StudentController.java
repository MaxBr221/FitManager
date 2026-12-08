package com.fitmanager.student;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequireAcademyStudent;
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
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cadastro, pesquisa paginada, consulta, perfil consolidado, atualização cadastral, objetivo e
 * contexto de treino, ciclo de vida de alunos (profissional) e autoatendimento de dados básicos do
 * aluno dentro do escopo autenticado da academia (ALU-01 a ALU-09).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/students")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Alunos",
        description = "Cadastro e gestão de alunos dentro do escopo autenticado da academia.")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @PostMapping
    @RequireAcademyProfessional
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Cadastrar aluno na academia autenticada do profissional",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Aluno cadastrado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Dados do aluno ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Vínculo ativo de aluno já existente para este usuário na academia.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Escopo ambíguo sem X-Academy-Id ou conta de usuário inativa (academia"
                                + " inativa no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentRegistrationResponse register(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Valid @RequestBody RegisterStudentRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return studentService.register(
                academyScope, actorId(authenticatedUser), request.toCommand());
    }

    @PutMapping("/{studentId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Atualizar dados cadastrais básicos de aluno da academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Aluno atualizado com sucesso."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador, dados do aluno ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Vínculo de aluno inativo, conta de usuário desativada ou escopo ambíguo"
                                + " sem X-Academy-Id (academia desativada no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentResponse update(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Valid @RequestBody UpdateStudentRequest request) {
        return studentService.update(academyScope, studentId, request.toCommand());
    }

    @GetMapping
    @RequireAcademyProfessional
    @Operation(
            summary = "Pesquisar, filtrar e listar alunos da academia autenticada",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de alunos retornada."),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetros de pesquisa/paginação ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Escopo ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentPageResponse list(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(description = "Busca case-insensitive por nome ou e-mail.")
                    @RequestParam(required = false)
                    @Size(
                            max = StudentSearchQuery.MAX_QUERY_LENGTH,
                            message = "A busca deve ter no máximo 254 caracteres.")
                    String q,
            @Parameter(description = "Filtra por vínculo ativo (true) ou desativado (false).")
                    @RequestParam(required = false)
                    Boolean active,
            @Parameter(description = "Filtra pelo status da conta do usuário.")
                    @RequestParam(required = false)
                    UserStatus userStatus,
            @Parameter(description = "Página (base zero).")
                    @RequestParam(defaultValue = "0")
                    @Min(value = 0, message = "A página deve ser maior ou igual a zero.")
                    int page,
            @Parameter(description = "Itens por página (1 a 100).")
                    @RequestParam(defaultValue = "20")
                    @Min(value = 1, message = "O tamanho da página deve ser no mínimo 1.")
                    @Max(
                            value = StudentSearchQuery.MAX_PAGE_SIZE,
                            message = "O tamanho da página deve ser no máximo 100.")
                    int size) {
        return studentService.list(
                academyScope, new StudentSearchQuery(q, active, userStatus, page, size));
    }

    @GetMapping("/me")
    @RequireAcademyStudent
    @Operation(
            summary = "Consultar os próprios dados básicos do aluno autenticado na academia",
            description =
                    "Identifica o aluno exclusivamente pelo usuário autenticado e pelo"
                            + " Escopo de Academia, omitindo observações internas do"
                            + " profissional.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o usuário possui múltiplos vínculos"
                                            + " ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Dados básicos do aluno retornados."),
        @ApiResponse(
                responseCode = "400",
                description = "Cabeçalho X-Academy-Id inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente, inválido ou usuário inativo.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a aluno ativo na academia selecionada (ou academia"
                                + " desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Escopo ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentSelfResponse getOwnProfile(
            @Parameter(hidden = true) AcademyScope academyScope,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return studentService.getOwnProfile(actorId(authenticatedUser), academyScope);
    }

    @GetMapping("/{studentId}")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar dados cadastrais básicos de um aluno da academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Aluno encontrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Escopo ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentResponse getById(
            @Parameter(hidden = true) AcademyScope academyScope, @PathVariable UUID studentId) {
        return studentService.getById(academyScope, studentId);
    }

    @GetMapping("/{studentId}/profile")
    @RequireAcademyProfessional
    @Operation(
            summary = "Consultar perfil consolidado do aluno na academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Perfil do aluno encontrado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "Escopo ambíguo sem X-Academy-Id.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentProfileResponse getProfile(
            @Parameter(hidden = true) AcademyScope academyScope, @PathVariable UUID studentId) {
        return studentService.getProfile(academyScope, studentId);
    }

    @PatchMapping("/{studentId}/deactivate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Desativar vínculo de aluno na academia preservando histórico",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Vínculo do aluno desativado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Academia inativa ou escopo ambíguo sem X-Academy-Id (academia inativa no"
                                + " escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentResponse deactivate(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return studentService.deactivate(academyScope, actorId(authenticatedUser), studentId);
    }

    @PatchMapping("/{studentId}/reactivate")
    @RequireAcademyProfessional
    @Operation(
            summary = "Reativar vínculo de aluno desativado na academia",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Vínculo do aluno reativado."),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Conta de usuário desativada, academia inativa ou escopo ambíguo sem"
                                + " X-Academy-Id (academia inativa no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentResponse reactivate(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return studentService.reactivate(academyScope, actorId(authenticatedUser), studentId);
    }

    @PatchMapping("/{studentId}/training-goal")
    @RequireAcademyProfessional
    @Operation(
            summary = "Registrar, atualizar ou limpar objetivo de treino do aluno",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Objetivo de treino atualizado."),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificador, objetivo de treino ou cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Vínculo de aluno inativo, conta de usuário desativada ou escopo ambíguo"
                                + " sem X-Academy-Id (academia desativada no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentResponse updateTrainingGoal(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Valid @RequestBody UpdateStudentTrainingGoalRequest request) {
        return studentService.updateTrainingGoal(academyScope, studentId, request.toCommand());
    }

    @PatchMapping("/{studentId}/training-context")
    @RequireAcademyProfessional
    @Operation(
            summary =
                    "Registrar, atualizar ou limpar nível de experiência, disponibilidade e"
                            + " observações do aluno",
            description =
                    "Substitui os três campos do contexto de treino; enviar null ou texto em"
                            + " branco remove o respectivo campo sem alterar objetivo nem dados"
                            + " cadastrais básicos.",
            parameters =
                    @Parameter(
                            in = ParameterIn.HEADER,
                            name = SecurityAuthorizationService.ACADEMY_ID_HEADER,
                            required = false,
                            description =
                                    "UUID da academia quando o profissional possui múltiplos"
                                            + " vínculos ativos."))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Contexto de treino atualizado."),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificador, nível de experiência, disponibilidade, observações ou"
                                + " cabeçalho X-Academy-Id inválidos.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token Bearer ausente ou inválido.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Acesso restrito a profissional ativo na academia selecionada (ou"
                                + " academia desativada).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Aluno não encontrado.",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description =
                        "Vínculo de aluno inativo, conta de usuário desativada ou escopo ambíguo"
                                + " sem X-Academy-Id (academia desativada no escopo retorna 403).",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public StudentResponse updateTrainingContext(
            @Parameter(hidden = true) AcademyScope academyScope,
            @PathVariable UUID studentId,
            @Valid @RequestBody UpdateStudentTrainingContextRequest request) {
        return studentService.updateTrainingContext(academyScope, studentId, request.toCommand());
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}

package com.fitmanager.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.security.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.ServletWebRequest;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = {
            GlobalExceptionHandlerTest.TestController.class,
            GlobalExceptionHandlerTest.MethodValidationController.class
        })
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    GlobalExceptionHandlerTest.TestController.class,
    GlobalExceptionHandlerTest.MethodValidationController.class
})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private com.fitmanager.security.JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    record SamplePayload(
            @NotBlank(message = "Nome é obrigatório.") String nome,
            @NotBlank(message = "Senha é obrigatória.")
                    @Size(min = 8, message = "Senha deve ter no mínimo 8 caracteres.")
                    String senha) {}

    @Validated
    @RestController
    @RequestMapping("/test-errors")
    static class TestController {

        @GetMapping("/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Aluno não encontrado.");
        }

        @GetMapping("/conflict")
        void conflict() {
            throw new ConflictException("E-mail já cadastrado.");
        }

        @GetMapping("/business-rule")
        void businessRule() {
            throw new BusinessRuleException("Somente ficha liberada pode ser exibida como atual.");
        }

        @GetMapping("/forbidden")
        void forbidden() {
            throw new ForbiddenException("Vínculo ativo com a academia é obrigatório.");
        }

        @GetMapping("/unauthorized")
        void unauthorized() {
            throw new UnauthorizedException("Credenciais inválidas", "E-mail ou senha inválidos.");
        }

        @GetMapping("/bad-request")
        void badRequest() {
            throw new BadRequestException("Cabeçalho 'X-Academy-Id' deve ser um UUID válido.");
        }

        @GetMapping("/access-denied")
        void accessDenied() {
            throw new AccessDeniedException("Denied");
        }

        @GetMapping("/authorization-denied")
        void authorizationDenied() {
            throw new AuthorizationDeniedException("Denied", new AuthorizationDecision(false));
        }

        @PostMapping("/validation")
        void validateBody(@Valid @RequestBody SamplePayload payload) {
            // Exercita Bean Validation no corpo JSON
        }

        @GetMapping("/param")
        void validateParam(
                @RequestParam @Min(value = 1, message = "Quantidade deve ser no mínimo 1.")
                        int quantidade) {
            // Exercita ConstraintViolationException em parâmetros
        }

        @GetMapping("/items/{id}")
        void pathType(@PathVariable Long id) {
            // Exercita MethodArgumentTypeMismatchException
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("SELECT * FROM segredos; password=123");
        }
    }

    @RestController
    @RequestMapping("/test-errors/method-validation")
    static class MethodValidationController {

        @GetMapping("/param")
        void validateMethodParam(
                @RequestParam @Min(value = 1, message = "Limite deve ser positivo.") int limite) {
            // Exercita HandlerMethodValidationException em controllers sem @Validated
        }
    }

    private ResultActions performAuthenticated(MockHttpServletRequestBuilder requestBuilder)
            throws Exception {
        return mockMvc.perform(requestBuilder.with(user("test-user")));
    }

    private ResultActions expectProblemDetail(
            ResultActions actions, int status, String title, String detail, String instance)
            throws Exception {
        return actions.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.detail").value(detail))
                .andExpect(jsonPath("$.instance").value(instance))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void mapsResourceNotFoundExceptionToProblemDetail404() throws Exception {
        expectProblemDetail(
                performAuthenticated(get("/test-errors/not-found")),
                404,
                "Recurso não encontrado",
                "Aluno não encontrado.",
                "/test-errors/not-found");
    }

    @Test
    void mapsConflictExceptionToProblemDetail409() throws Exception {
        expectProblemDetail(
                performAuthenticated(get("/test-errors/conflict")),
                409,
                "Conflito de dados",
                "E-mail já cadastrado.",
                "/test-errors/conflict");
    }

    @Test
    void mapsBusinessRuleExceptionToProblemDetail422() throws Exception {
        expectProblemDetail(
                performAuthenticated(get("/test-errors/business-rule")),
                422,
                "Regra de negócio violada",
                "Somente ficha liberada pode ser exibida como atual.",
                "/test-errors/business-rule");
    }

    @Test
    void mapsForbiddenExceptionToProblemDetail403() throws Exception {
        expectProblemDetail(
                performAuthenticated(get("/test-errors/forbidden")),
                403,
                "Acesso negado",
                "Vínculo ativo com a academia é obrigatório.",
                "/test-errors/forbidden");
    }

    @Test
    void mapsBadRequestExceptionAndAccessDeniedExceptionToProblemDetail() throws Exception {
        expectProblemDetail(
                performAuthenticated(get("/test-errors/bad-request")),
                400,
                "Requisição inválida",
                "Cabeçalho 'X-Academy-Id' deve ser um UUID válido.",
                "/test-errors/bad-request");

        expectProblemDetail(
                performAuthenticated(get("/test-errors/access-denied")),
                403,
                "Acesso negado",
                "Acesso negado.",
                "/test-errors/access-denied");

        expectProblemDetail(
                performAuthenticated(get("/test-errors/authorization-denied")),
                403,
                "Acesso negado",
                "Acesso negado.",
                "/test-errors/authorization-denied");

        mockMvc.perform(get("/test-errors/not-found"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")));

        GlobalExceptionHandler directHandler = new GlobalExceptionHandler();
        ServletWebRequest directRequest =
                new ServletWebRequest(new MockHttpServletRequest("GET", "/test-errors/direct"));
        AuthorizationDeniedException deniedException =
                new AuthorizationDeniedException("Denied", new AuthorizationDecision(false));
        try {
            SecurityContextHolder.clearContext();
            assertThatThrownBy(
                            () ->
                                    directHandler.handleAccessDeniedException(
                                            deniedException, directRequest))
                    .isSameAs(deniedException);

            SecurityContextHolder.getContext()
                    .setAuthentication(
                            new AnonymousAuthenticationToken(
                                    "key",
                                    "anonymousUser",
                                    AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            assertThatThrownBy(
                            () ->
                                    directHandler.handleAccessDeniedException(
                                            deniedException, directRequest))
                    .isSameAs(deniedException);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void mapsUnauthorizedExceptionToProblemDetail401() throws Exception {
        expectProblemDetail(
                performAuthenticated(get("/test-errors/unauthorized")),
                401,
                "Credenciais inválidas",
                "E-mail ou senha inválidos.",
                "/test-errors/unauthorized");
    }

    @Test
    void mapsBodyValidationErrorsSortedByFieldWithoutExposingRejectedValues() throws Exception {
        MvcResult result =
                expectProblemDetail(
                                performAuthenticated(
                                        post("/test-errors/validation")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"nome\":\"\",\"senha\":\"s123\"}")),
                                400,
                                "Erro de validação",
                                "Um ou mais campos estão inválidos.",
                                "/test-errors/validation")
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("nome"))
                        .andExpect(jsonPath("$.errors[0].message").value("Nome é obrigatório."))
                        .andExpect(jsonPath("$.errors[1].field").value("senha"))
                        .andExpect(
                                jsonPath("$.errors[1].message")
                                        .value("Senha deve ter no mínimo 8 caracteres."))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("s123");
    }

    @Test
    void mapsConstraintViolationExceptionTo400WithoutExposingRejectedValue() throws Exception {
        MvcResult result =
                expectProblemDetail(
                                performAuthenticated(
                                        get("/test-errors/param").param("quantidade", "0")),
                                400,
                                "Erro de validação",
                                "Um ou mais campos estão inválidos.",
                                "/test-errors/param")
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value("quantidade"))
                        .andExpect(
                                jsonPath("$.errors[0].message")
                                        .value("Quantidade deve ser no mínimo 1."))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("invalidValue");
    }

    @Test
    void mapsHandlerMethodValidationExceptionTo400WithoutExposingRejectedValue()
            throws Exception {
        MvcResult result =
                expectProblemDetail(
                                performAuthenticated(
                                        get("/test-errors/method-validation/param")
                                                .param("limite", "0")),
                                400,
                                "Erro de validação",
                                "Um ou mais campos estão inválidos.",
                                "/test-errors/method-validation/param")
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value("limite"))
                        .andExpect(
                                jsonPath("$.errors[0].message")
                                        .value("Limite deve ser positivo."))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("invalidValue");
    }

    @Test
    void mapsMalformedJsonTo400WithSafeMessage() throws Exception {
        MvcResult result =
                expectProblemDetail(
                                performAuthenticated(
                                        post("/test-errors/validation")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{ invalid json")),
                                400,
                                "Requisição inválida",
                                "Corpo da requisição ausente ou em formato JSON inválido.",
                                "/test-errors/validation")
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("JsonParseException")
                .doesNotContain("invalid json");
    }

    @Test
    void mapsTypeMismatchTo400WithSafeMessage() throws Exception {
        MvcResult result =
                expectProblemDetail(
                                performAuthenticated(get("/test-errors/items/abc-invalido")),
                                400,
                                "Parâmetro inválido",
                                "Parâmetro 'id' com valor inválido.",
                                "/test-errors/items/abc-invalido")
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("NumberFormatException")
                .doesNotContain("java.lang");
    }

    @Test
    void enrichesSuperclassMvcProblemDetailWithTimestampAndInstance() throws Exception {
        performAuthenticated(delete("/test-errors/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.instance").value("/test-errors/not-found"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void mapsUnexpectedExceptionTo500WithoutLeakingInternalDetails() throws Exception {
        MvcResult result =
                expectProblemDetail(
                                performAuthenticated(get("/test-errors/unexpected")),
                                500,
                                "Erro interno do servidor",
                                "Ocorreu um erro interno inesperado.",
                                "/test-errors/unexpected")
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("SELECT")
                .doesNotContain("segredos")
                .doesNotContain("password=123")
                .doesNotContain("IllegalStateException");
    }
}

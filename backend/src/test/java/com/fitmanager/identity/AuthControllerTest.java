package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.security.SecurityConfig;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag("unit")
@WebMvcTest(
        properties = "FITMANAGER_DOTENV_IMPORT=",
        controllers = {
            AuthController.class,
            AuthControllerTest.PrivateProbeController.class
        })
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    AuthController.class,
    AuthControllerTest.PrivateProbeController.class
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessActivationService accessActivationService;

    @RestController
    @RequestMapping("/api/v1/private-probe")
    static class PrivateProbeController {

        @GetMapping
        String protectedResource() {
            return "secret";
        }
    }

    @Test
    void activatesAccountWithoutAuthenticationAndReturnsSafeResponse() throws Exception {
        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Instant activatedAt = Instant.parse("2026-12-03T15:30:00Z");

        when(accessActivationService.activate("token-unico-valido", "SenhaForte!123"))
                .thenReturn(
                        new ActivationResult(
                                userId, "ana@fitmanager.com", UserStatus.ACTIVE, activatedAt));

        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"token\":\"token-unico-valido\",\"password\":\"SenhaForte!123\"}"))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.userId").value(userId.toString()))
                        .andExpect(jsonPath("$.email").value("ana@fitmanager.com"))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andExpect(jsonPath("$.activatedAt").value(activatedAt.toString()))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("passwordHash")
                .doesNotContain("SenhaForte!123")
                .doesNotContain("token-unico-valido");

        verify(accessActivationService).activate("token-unico-valido", "SenhaForte!123");
    }

    @Test
    void rejectsInvalidActivationPayloadWithProblemDetail400WithoutLeakingPassword()
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"token\":\"\",\"password\":\"s123\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(
                                                MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.title").value("Erro de validação"))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("password"))
                        .andExpect(jsonPath("$.errors[1].field").value("token"))
                        .andExpect(jsonPath("$.timestamp").isNotEmpty())
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("s123");
        verifyNoInteractions(accessActivationService);
    }

    @Test
    void mapsInvalidActivationTokenExceptionToProblemDetail422() throws Exception {
        when(accessActivationService.activate("token-invalido", "SenhaForte!123"))
                .thenThrow(new BusinessRuleException("Token de ativação inválido ou expirado."));

        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\"token-invalido\",\"password\":\"SenhaForte!123\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negócio violada"))
                .andExpect(jsonPath("$.detail").value("Token de ativação inválido ou expirado."))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/activate"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void deniesUnauthenticatedRequestsToPrivateApiV1RoutesWith403() throws Exception {
        mockMvc.perform(get("/api/v1/private-probe")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/auth/activate")).andExpect(status().isForbidden());
    }
}

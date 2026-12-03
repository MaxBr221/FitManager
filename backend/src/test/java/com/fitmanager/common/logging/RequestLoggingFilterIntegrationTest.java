package com.fitmanager.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.identity.ActivationTokenRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.JwtTokenService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestPasswordHashes;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@IntegrationTest
@Import(RequestLoggingFilterIntegrationTest.ProbeController.class)
@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingFilterIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActivationTokenRepository activationTokenRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private JwtTokenService jwtTokenService;

    private String bearerJwt;

    @RestController
    @RequestMapping("/test-logging")
    static class ProbeController {

        @PostMapping("/echo")
        String echo(
                @RequestParam(required = false) String token, @RequestBody String payload) {
            return "ok";
        }

        @PostMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("SELECT * FROM segredos; password=123");
        }
    }

    @BeforeEach
    void prepareAuthenticatedProbeUser() {
        cleanDatabase();
        User probeUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Probe Logging",
                                "logging-probe@fitmanager.com",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        this.bearerJwt =
                jwtTokenService
                        .issueAccessToken(probeUser.getId(), probeUser.getEmail())
                        .token();
    }

    @AfterEach
    void clearMdcAndResetFilterLevel() {
        MDC.clear();
        requestLoggingFilterLogger().setLevel(null);
        cleanDatabase();
    }

    private void cleanDatabase() {
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    private Logger requestLoggingFilterLogger() {
        return (Logger) LoggerFactory.getLogger(RequestLoggingFilter.class);
    }

    private List<JsonNode> parseJsonLines(String output) {
        return Arrays.stream(output.split("\\R"))
                .map(String::trim)
                .filter(line -> line.startsWith("{"))
                .map(
                        line -> {
                            try {
                                return objectMapper.readTree(line);
                            } catch (Exception ex) {
                                throw new AssertionError("Linha JSON inválida nos logs: " + line, ex);
                            }
                        })
                .toList();
    }

    @Test
    void preservesValidRequestIdExcludesSensitiveHttpDataAndClearsMdc(CapturedOutput output)
            throws Exception {
        int baselineOffset = output.getOut().length();
        MDC.put("unrelatedKey", "keep-me");

        mockMvc.perform(
                        post("/test-logging/echo?token=secret-query-token")
                                .header("X-Request-Id", "req-valid_01.abc")
                                .header("Authorization", "Bearer " + bearerJwt)
                                .header("Cookie", "SESSION=top-secret-cookie")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"senha\":\"MinhaSenha123\",\"cpf\":\"123.456.789-00\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", "req-valid_01.abc"));

        assertThat(MDC.get("requestId")).isNull();
        assertThat(MDC.get("unrelatedKey")).isEqualTo("keep-me");

        String newLogs = output.getOut().substring(baselineOffset);
        assertThat(newLogs)
                .doesNotContain(bearerJwt)
                .doesNotContain("secret-query-token")
                .doesNotContain("top-secret-cookie")
                .doesNotContain("MinhaSenha123")
                .doesNotContain("123.456.789-00");

        List<JsonNode> entries = parseJsonLines(newLogs);
        assertThat(entries)
                .anySatisfy(
                        node -> {
                            assertThat(node.path("level").asText()).isEqualTo("INFO");
                            assertThat(node.path("requestId").asText())
                                    .isEqualTo("req-valid_01.abc");
                            assertThat(node.path("method").asText()).isEqualTo("POST");
                            assertThat(node.path("path").asText())
                                    .isEqualTo("/test-logging/echo");
                            assertThat(node.path("status").asInt()).isEqualTo(200);
                            assertThat(node.path("durationMs").asLong()).isGreaterThanOrEqualTo(0L);
                        });
    }

    @Test
    void replacesMaliciousOrInvalidRequestIdWithGeneratedUuid(CapturedOutput output)
            throws Exception {
        int baselineOffset = output.getOut().length();

        MvcResult result =
                mockMvc.perform(
                                post("/test-logging/echo")
                                        .header("Authorization", "Bearer " + bearerJwt)
                                        .header("X-Request-Id", "bad invalid;forged=true")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"ping\":true}"))
                        .andExpect(status().isOk())
                        .andReturn();

        String returnedId = result.getResponse().getHeader("X-Request-Id");
        assertThat(returnedId).isNotNull();
        assertThat(UUID.fromString(returnedId).toString()).isEqualTo(returnedId);

        String newLogs = output.getOut().substring(baselineOffset);
        assertThat(newLogs).doesNotContain("forged=true");
        List<JsonNode> entries = parseJsonLines(newLogs);
        assertThat(entries)
                .anySatisfy(node -> assertThat(node.path("requestId").asText()).isEqualTo(returnedId));
    }

    @Test
    void logsHealthEndpointAtDebugInsteadOfInfo(CapturedOutput output) throws Exception {
        int infoOffset = output.getOut().length();
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        String infoLogs = output.getOut().substring(infoOffset);
        assertThat(parseJsonLines(infoLogs))
                .noneSatisfy(
                        node -> assertThat(node.path("path").asText()).isEqualTo("/actuator/health"));

        requestLoggingFilterLogger().setLevel(Level.DEBUG);

        int debugOffset = output.getOut().length();
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        String debugLogs = output.getOut().substring(debugOffset);
        assertThat(parseJsonLines(debugLogs))
                .anySatisfy(
                        node -> {
                            assertThat(node.path("level").asText()).isEqualTo("DEBUG");
                            assertThat(node.path("path").asText()).isEqualTo("/actuator/health");
                            assertThat(node.path("status").asInt()).isEqualTo(200);
                        });
    }

    @Test
    void masksUnexpectedExceptionSecretsLoggedByGlobalExceptionHandler(CapturedOutput output)
            throws Exception {
        int baselineOffset = output.getOut().length();

        mockMvc.perform(
                        post("/test-logging/unexpected")
                                .header("Authorization", "Bearer " + bearerJwt)
                                .header("X-Request-Id", "req-err-500"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string("X-Request-Id", "req-err-500"));

        String newLogs = output.getOut().substring(baselineOffset);
        assertThat(newLogs).doesNotContain("password=123");

        List<JsonNode> entries = parseJsonLines(newLogs);
        assertThat(entries)
                .anySatisfy(
                        node -> {
                            assertThat(node.path("level").asText()).isEqualTo("ERROR");
                            assertThat(node.path("requestId").asText()).isEqualTo("req-err-500");
                            assertThat(node.path("error").path("message").asText())
                                    .contains("password=[REDACTED]")
                                    .doesNotContain("password=123");
                        });
    }
}

package com.fitmanager.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.FitmanagerApplication;
import com.fitmanager.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

@Tag("integration")
@ExtendWith(OutputCaptureExtension.class)
class LoggingProfileIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void resetLoggingBeforeTest() {
        LoggingSystem.get(FitmanagerApplication.class.getClassLoader()).cleanUp();
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
        LoggingSystem.get(FitmanagerApplication.class.getClassLoader()).cleanUp();
    }

    private SpringApplicationBuilder baseBuilder(WebApplicationType webType, String... properties) {
        var postgres = TestcontainersConfiguration.POSTGRES;
        return new SpringApplicationBuilder(FitmanagerApplication.class)
                .web(webType)
                .properties(
                        "spring.main.banner-mode=off",
                        "FITMANAGER_DOTENV_IMPORT=",
                        "DB_URL=" + postgres.getJdbcUrl(),
                        "DB_USERNAME=" + postgres.getUsername(),
                        "DB_PASSWORD=" + postgres.getPassword(),
                        "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long")
                .properties(properties);
    }

    @Test
    void defaultProfileEmitsValidStructuredJsonAndMasksSensitiveEvents(CapturedOutput output)
            throws Exception {
        int startOffset = output.getOut().length();

        try (ConfigurableApplicationContext ignored =
                baseBuilder(WebApplicationType.NONE, "spring.profiles.active=").run()) {
            Logger probeLogger = LoggerFactory.getLogger("com.fitmanager.logging.DefaultProbe");
            probeLogger.error(
                    "Falha joao@academia.com cpf 123.456.789-00 Bearer raw-jwt password=abc",
                    new IllegalStateException("token=secret99"));
        }

        String emitted = output.getOut().substring(startOffset);
        List<String> appLines =
                Arrays.stream(emitted.split("\\R"))
                        .map(String::trim)
                        .filter(line -> line.contains("fitmanager-backend"))
                        .toList();

        assertThat(appLines).isNotEmpty();
        for (String line : appLines) {
            JsonNode json = objectMapper.readTree(line);
            assertThat(json.path("service").asText()).isEqualTo("fitmanager-backend");
        }

        assertThat(emitted)
                .contains("j***@academia.com")
                .contains("[REDACTED_CPF]")
                .contains("Bearer [REDACTED]")
                .contains("password=[REDACTED]")
                .contains("token=[REDACTED]")
                .doesNotContain("joao@academia.com")
                .doesNotContain("123.456.789-00")
                .doesNotContain("raw-jwt")
                .doesNotContain("password=abc")
                .doesNotContain("secret99");
    }

    @Test
    void devProfileEmitsReadableConsoleWithRequestIdAndMasking(CapturedOutput output)
            throws Exception {
        int startOffset = output.getOut().length();

        try (ConfigurableApplicationContext context =
                baseBuilder(WebApplicationType.SERVLET, "server.port=0")
                        .profiles("dev")
                        .run()) {
            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            HttpResponse<String> response =
                    HttpClient.newHttpClient()
                            .send(
                                    HttpRequest.newBuilder(
                                                    URI.create(
                                                            "http://localhost:"
                                                                    + port
                                                                    + "/v3/api-docs"))
                                            .header("X-Request-Id", "dev-trace-77")
                                            .GET()
                                            .build(),
                                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("X-Request-Id")).contains("dev-trace-77");

            MDC.put("requestId", "dev-mdc-88");
            Logger probeLogger = LoggerFactory.getLogger("com.fitmanager.logging.DevProbe");
            probeLogger.error(
                    "Dev log maria@fit.com cpf 111.222.333-44 Bearer dev-secret-jwt",
                    new IllegalStateException("password=devpass"));
        }

        String emitted = output.getOut().substring(startOffset);
        List<String> probeLines =
                Arrays.stream(emitted.split("\\R"))
                        .filter(line -> line.contains("DevProbe") || line.contains("RequestLoggingFilter"))
                        .toList();

        assertThat(probeLines).isNotEmpty();
        assertThat(probeLines).allSatisfy(line -> assertThat(line.trim()).doesNotStartWith("{"));
        assertThat(emitted)
                .contains("[requestId=dev-trace-77]")
                .contains("[requestId=dev-mdc-88]")
                .contains("m***@fit.com")
                .contains("[REDACTED_CPF]")
                .contains("Bearer [REDACTED]")
                .contains("password=[REDACTED]")
                .doesNotContain("maria@fit.com")
                .doesNotContain("111.222.333-44")
                .doesNotContain("dev-secret-jwt")
                .doesNotContain("devpass");
    }

    @Test
    void logFormatOverrideSwitchesDevProfileToJsonOutput(CapturedOutput output) throws Exception {
        int startOffset = output.getOut().length();

        try (ConfigurableApplicationContext ignored =
                baseBuilder(WebApplicationType.NONE, "LOG_FORMAT=json").profiles("dev").run()) {
            Logger probeLogger = LoggerFactory.getLogger("com.fitmanager.logging.OverrideProbe");
            probeLogger.info("Override json check");
        }

        String emitted = output.getOut().substring(startOffset);
        List<String> overrideLines =
                Arrays.stream(emitted.split("\\R"))
                        .map(String::trim)
                        .filter(line -> line.contains("OverrideProbe"))
                        .toList();

        assertThat(overrideLines).hasSize(1);
        JsonNode json = objectMapper.readTree(overrideLines.getFirst());
        assertThat(json.path("level").asText()).isEqualTo("INFO");
        assertThat(json.path("service").asText()).isEqualTo("fitmanager-backend");
        assertThat(json.path("message").asText()).isEqualTo("Override json check");
    }

    @Test
    void emptyOrBuiltInLogFormatInDefaultProfileFailsClosedToSanitizedJson(CapturedOutput output)
            throws Exception {
        int startOffset = output.getOut().length();

        try (ConfigurableApplicationContext ignored =
                baseBuilder(WebApplicationType.NONE, "spring.profiles.active=", "LOG_FORMAT=ecs")
                        .run()) {
            Logger probeLogger = LoggerFactory.getLogger("com.fitmanager.logging.FailClosedProbe");
            probeLogger.info("Check jwt=raw-secret-jwt");
        }

        String emitted = output.getOut().substring(startOffset);
        List<String> probeLines =
                Arrays.stream(emitted.split("\\R"))
                        .map(String::trim)
                        .filter(line -> line.contains("FailClosedProbe"))
                        .toList();

        assertThat(probeLines).hasSize(1);
        JsonNode json = objectMapper.readTree(probeLines.getFirst());
        assertThat(json.path("message").asText())
                .contains("jwt=[REDACTED]")
                .doesNotContain("raw-secret-jwt");
    }
}

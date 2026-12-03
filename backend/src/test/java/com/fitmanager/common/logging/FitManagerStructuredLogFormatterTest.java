package com.fitmanager.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import org.springframework.mock.env.MockEnvironment;

@Tag("unit")
class FitManagerStructuredLogFormatterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    record SampleRecord(String token, String email) {}

    private LoggingEvent createEvent(
            Level level, String message, Throwable throwable, Map<String, String> mdc) {
        LoggerContext context = new LoggerContext();
        Logger logger = context.getLogger("com.fitmanager.test.SampleService");
        LoggingEvent event =
                new LoggingEvent(Logger.FQCN, logger, level, message, throwable, null);
        event.setTimeStamp(Instant.parse("2026-12-02T15:30:00Z").toEpochMilli());
        event.setThreadName("http-nio-8080-exec-1");
        if (mdc != null) {
            event.setMDCPropertyMap(mdc);
        }
        return event;
    }

    @Test
    void formatsStructuredJsonAndMasksSensitiveMessageExceptionMdcAndKeyValues() throws Exception {
        FitManagerStructuredLogFormatter formatter =
                new FitManagerStructuredLogFormatter(
                        new MockEnvironment()
                                .withProperty("spring.application.name", "fitmanager-backend"));

        IllegalStateException exception =
                new IllegalStateException(
                        "SELECT * FROM users WHERE cpf=12345678900; password=123; jwt=raw-exc-jwt; Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig");
        LoggingEvent event =
                createEvent(
                        Level.ERROR,
                        "Falha login joao.silva@academia.com cpf 123.456.789-00 token=abc-123 jwt=raw-msg-jwt credential=raw-cred Bearer eyJhbGciOiJIUzI1NiJ9.msg Basic dXNlcjpwYXNz id=12345678901 {\"senha\":\"Segredo!9\",\"apiKey\":\"key-999\",\"jwt\":\"json-jwt\"}",
                        exception,
                        Map.of(
                                "requestId", "req-42",
                                "authorization", "Bearer leak",
                                "password", "secret",
                                "note", "user=maria@fit.com cookie=sid123"));
        event.addKeyValuePair(new KeyValuePair("method", "POST"));
        event.addKeyValuePair(new KeyValuePair("status", 500));
        event.addKeyValuePair(new KeyValuePair("jwtSecret", "raw-secret"));
        event.addKeyValuePair(new KeyValuePair("detail", "cpf=98765432100"));
        event.addKeyValuePair(
                new KeyValuePair(
                        "payloadMap",
                        Map.of("senha", "hidden", "contact", "carlos@fit.com")));
        event.addKeyValuePair(
                new KeyValuePair("payloadObj", new SampleRecord("obj-secret", "ana@fit.com")));

        String jsonOutput = formatter.format(event);

        assertThat(jsonOutput).endsWith("\n");
        assertThat(jsonOutput.trim()).doesNotContain("\n");

        JsonNode root = objectMapper.readTree(jsonOutput);
        assertThat(root.path("timestamp").asText()).isEqualTo("2026-12-02T15:30:00Z");
        assertThat(root.path("level").asText()).isEqualTo("ERROR");
        assertThat(root.path("service").asText()).isEqualTo("fitmanager-backend");
        assertThat(root.path("logger").asText()).isEqualTo("com.fitmanager.test.SampleService");
        assertThat(root.path("thread").asText()).isEqualTo("http-nio-8080-exec-1");
        assertThat(root.path("requestId").asText()).isEqualTo("req-42");
        assertThat(root.path("method").asText()).isEqualTo("POST");
        assertThat(root.path("status").isInt()).isTrue();
        assertThat(root.path("status").asInt()).isEqualTo(500);
        assertThat(root.has("authorization")).isFalse();
        assertThat(root.has("password")).isFalse();
        assertThat(root.has("jwtSecret")).isFalse();
        assertThat(root.path("note").asText())
                .contains("m***@fit.com")
                .doesNotContain("maria@fit.com")
                .doesNotContain("sid123");
        assertThat(root.path("detail").asText())
                .doesNotContain("98765432100")
                .contains("[REDACTED_CPF]");
        assertThat(root.path("payloadMap").has("senha")).isFalse();
        assertThat(root.path("payloadMap").path("contact").asText()).isEqualTo("c***@fit.com");
        assertThat(root.path("payloadObj").asText())
                .doesNotContain("obj-secret")
                .doesNotContain("ana@fit.com")
                .contains("token=[REDACTED]")
                .contains("a***@fit.com");

        String maskedMessage = root.path("message").asText();
        assertThat(maskedMessage)
                .contains("j***@academia.com")
                .contains("[REDACTED_CPF]")
                .contains("Bearer [REDACTED]")
                .contains("Basic [REDACTED]")
                .contains("jwt=[REDACTED]")
                .contains("credential=[REDACTED]")
                .contains("\"jwt\":\"[REDACTED]\"")
                .contains("id=12345678901")
                .doesNotContain("joao.silva@academia.com")
                .doesNotContain("123.456.789-00")
                .doesNotContain("abc-123")
                .doesNotContain("raw-msg-jwt")
                .doesNotContain("raw-cred")
                .doesNotContain("json-jwt")
                .doesNotContain("eyJhbGciOi")
                .doesNotContain("dXNlcjpwYXNz")
                .doesNotContain("Segredo!9")
                .doesNotContain("key-999");

        JsonNode errorNode = root.path("error");
        assertThat(errorNode.path("type").asText()).isEqualTo(IllegalStateException.class.getName());
        assertThat(errorNode.path("message").asText())
                .doesNotContain("12345678900")
                .doesNotContain("password=123")
                .doesNotContain("raw-exc-jwt")
                .doesNotContain("eyJhbGciOiJIUzI1NiJ9")
                .contains("[REDACTED_CPF]")
                .contains("jwt=[REDACTED]")
                .contains("[REDACTED]");
        assertThat(errorNode.path("stackTrace").asText())
                .doesNotContain("12345678900")
                .doesNotContain("password=123")
                .doesNotContain("raw-exc-jwt")
                .doesNotContain("eyJhbGciOiJIUzI1NiJ9");
    }
}

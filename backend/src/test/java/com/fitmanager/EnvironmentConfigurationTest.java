package com.fitmanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

@Tag("integration")
class EnvironmentConfigurationTest {

    private SpringApplicationBuilder baseBuilder(WebApplicationType webType, String... properties) {
        return new SpringApplicationBuilder(FitmanagerApplication.class)
                .web(webType)
                .properties("spring.main.banner-mode=off")
                .properties(properties);
    }

    @Test
    void applicationFailsClosedWithoutDevProfileOrDatabaseCredentials() {
        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ignored =
                    baseBuilder(WebApplicationType.NONE)
                            .run("--FITMANAGER_DOTENV_IMPORT=")) {
                // Expected to fail before context finishes starting
            }
        }).isInstanceOf(Exception.class);
    }

    @Test
    void applicationFailsClosedOutsideDevWhenJwtSecretIsMissingOrTooShort() {
        var postgres = TestcontainersConfiguration.POSTGRES;

        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ignored =
                    baseBuilder(
                                    WebApplicationType.NONE,
                                    "DB_URL=" + postgres.getJdbcUrl(),
                                    "DB_USERNAME=" + postgres.getUsername(),
                                    "DB_PASSWORD=" + postgres.getPassword())
                            .run("--FITMANAGER_DOTENV_IMPORT=")) {
                // Missing JWT_SECRET outside dev must fail startup
            }
        }).isInstanceOf(Exception.class);

        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ignored =
                    baseBuilder(
                                    WebApplicationType.NONE,
                                    "DB_URL=" + postgres.getJdbcUrl(),
                                    "DB_USERNAME=" + postgres.getUsername(),
                                    "DB_PASSWORD=" + postgres.getPassword(),
                                    "JWT_SECRET=too-short-secret")
                            .run("--FITMANAGER_DOTENV_IMPORT=")) {
                // Weak JWT_SECRET (< 32 bytes) must fail startup
            }
        }).isInstanceOf(Exception.class);

        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ignored =
                    baseBuilder(
                                    WebApplicationType.NONE,
                                    "DB_URL=" + postgres.getJdbcUrl(),
                                    "DB_USERNAME=" + postgres.getUsername(),
                                    "DB_PASSWORD=" + postgres.getPassword(),
                                    "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long",
                                    "AUTH_BCRYPT_STRENGTH=9")
                            .run("--FITMANAGER_DOTENV_IMPORT=")) {
                // Weak AUTH_BCRYPT_STRENGTH (< 10) must fail startup
            }
        }).isInstanceOf(Exception.class);
    }

    @Test
    void devProfileStartsServletAppWithHealthUpUsingLocalDefaults() throws Exception {
        String jdbcUrl = TestcontainersConfiguration.POSTGRES.getJdbcUrl();

        try (ConfigurableApplicationContext context =
                baseBuilder(WebApplicationType.SERVLET, "DB_URL=" + jdbcUrl)
                        .profiles("dev")
                        .run("--FITMANAGER_DOTENV_IMPORT=", "--server.port=0")) {
            assertThat(context.getEnvironment().getActiveProfiles()).contains("dev");
            assertThat(context.getBean(DataSource.class)).isNotNull();

            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(
                            HttpRequest.newBuilder(
                                            URI.create("http://localhost:" + port + "/actuator/health"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"status\":\"UP\"").doesNotContain("components");
        }
    }

    @Test
    void applicationLoadsOptionalDotEnvFileAndActivatesProfile(@TempDir Path tempDir)
            throws Exception {
        var postgres = TestcontainersConfiguration.POSTGRES;

        Path envFile = tempDir.resolve(".env");
        Files.writeString(
                envFile,
                String.join(
                                "\n",
                                "SPRING_PROFILES_ACTIVE=dev",
                                "DB_URL=" + postgres.getJdbcUrl(),
                                "SERVER_PORT=0")
                        + "\n");

        try (ConfigurableApplicationContext context =
                baseBuilder(
                                WebApplicationType.NONE,
                                "FITMANAGER_DOTENV_IMPORT=optional:file:"
                                        + envFile.toAbsolutePath().toString().replace("\\", "/")
                                        + "[.properties]")
                        .run()) {
            assertThat(context.getEnvironment().getActiveProfiles()).contains("dev");
            assertThat(context.getEnvironment().getProperty("DB_URL"))
                    .isEqualTo(postgres.getJdbcUrl());
            assertThat(context.getBean(DataSource.class)).isNotNull();
        }
    }
}

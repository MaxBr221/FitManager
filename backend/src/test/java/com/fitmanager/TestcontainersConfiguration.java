package com.fitmanager;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    public static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("fitmanager")
                    .withUsername("fitmanager")
                    .withPassword("fitmanager")
                    .withCommand("postgres", "-c", "max_connections=300")
                    .waitingFor(
                            Wait.forLogMessage(
                                            ".*database system is ready to accept connections.*\\s",
                                            2)
                                    .withStartupTimeout(Duration.ofMinutes(3)));

    static {
        POSTGRES.start();
    }

    /**
     * Registra propriedades JDBC sem expor o {@link PostgreSQLContainer} como bean gerenciado,
     * impedindo que contextos {@code @DirtiesContext} encerrem o container compartilhado no meio da
     * suíte (o Ryuk da Testcontainers remove o container ao encerrar a JVM).
     */
    @Bean
    DynamicPropertyRegistrar postgresPropertiesRegistrar() {
        return registry -> {
            if (!POSTGRES.isRunning()) {
                POSTGRES.start();
            }
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        };
    }
}

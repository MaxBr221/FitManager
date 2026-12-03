package com.fitmanager.support;

import com.fitmanager.TestcontainersConfiguration;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Meta-anotação padrão para testes de integração Spring Boot com PostgreSQL via Testcontainers e
 * {@code MockMvc}, isolados de arquivos {@code .env} locais e classificados com {@code integration}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@Tag("integration")
@SpringBootTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "spring.profiles.active=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {}

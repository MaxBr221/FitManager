package com.fitmanager.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configura a especificação base OpenAPI 3 do FitManager.
 *
 * <p>O esquema {@code bearerAuth} é pré-registrado em {@link Components} para uso futuro por
 * endpoints autenticados, sem impor requisito global de segurança antes da implementação de
 * autenticação em {@code AUT-03}.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    OpenAPI fitManagerOpenApi() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("FitManager API")
                                .description(
                                        "API REST para gestão de academias, alunos, exercícios e"
                                                + " treinos do FitManager.")
                                .version("v1"))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        BEARER_AUTH_SCHEME,
                                        new SecurityScheme()
                                                .name(BEARER_AUTH_SCHEME)
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .bearerFormat("JWT")));
    }
}

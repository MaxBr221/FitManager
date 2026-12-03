package com.fitmanager.security;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registra resolução automática de {@link com.fitmanager.common.tenancy.AcademyScope} em MVC. */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBean(SecurityAuthorizationService.class)
public class SecurityWebConfig implements WebMvcConfigurer {

    private final SecurityAuthorizationService authorizationService;

    public SecurityWebConfig(SecurityAuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new AcademyScopeArgumentResolver(authorizationService));
    }
}

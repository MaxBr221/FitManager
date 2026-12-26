package com.fitmanager.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.billing.BillingProperties;
import com.fitmanager.common.exception.ProblemDetailSupport;
import com.fitmanager.common.logging.RequestLoggingFilter;
import com.fitmanager.identity.PasswordProperties;
import com.fitmanager.identity.PasswordResetProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Configuração de segurança HTTP stateless, CORS fail-closed, codificador BCrypt, autenticação
 * Bearer JWT e proteção declarativa por papel/escopo (AUT-05, SEG-05).
 */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({
    PasswordProperties.class,
    PasswordResetProperties.class,
    CorsProperties.class,
    BillingProperties.class
})
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder(PasswordProperties passwordProperties) {
        return new BCryptPasswordEncoder(passwordProperties.bcryptStrength());
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.allowedOrigins());
        configuration.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(
                List.of(
                        HttpHeaders.AUTHORIZATION,
                        HttpHeaders.CONTENT_TYPE,
                        HttpHeaders.ACCEPT,
                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                        RequestLoggingFilter.REQUEST_ID_HEADER));
        configuration.setExposedHeaders(
                List.of(HttpHeaders.LOCATION, RequestLoggingFilter.REQUEST_ID_HEADER));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", configuration);
        return source;
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            JwtToAuthenticatedUserConverter jwtConverter,
            ObjectMapper objectMapper,
            ObjectProvider<Clock> clockProvider)
            throws Exception {
        Clock clock = clockProvider.getIfAvailable(Clock::systemUTC);
        AuthenticationEntryPoint entryPoint = unauthorizedEntryPoint(objectMapper, clock);
        AccessDeniedHandler deniedHandler = forbiddenAccessDeniedHandler(objectMapper, clock);

        PathPatternRequestMatcher.Builder matcherBuilder = PathPatternRequestMatcher.withDefaults();
        RequestMatcher publicEndpoints =
                new OrRequestMatcher(
                        matcherBuilder.matcher(HttpMethod.POST, "/api/v1/auth/activate"),
                        matcherBuilder.matcher(HttpMethod.POST, "/api/v1/auth/login"),
                        matcherBuilder.matcher(
                                HttpMethod.POST, "/api/v1/auth/password-reset/request"),
                        matcherBuilder.matcher(
                                HttpMethod.POST, "/api/v1/auth/password-reset/confirm"),
                        matcherBuilder.matcher(HttpMethod.POST, "/api/v1/billing/webhooks"),
                        matcherBuilder.matcher(HttpMethod.GET, "/actuator/health"),
                        matcherBuilder.matcher(HttpMethod.GET, "/actuator/health/**"),
                        matcherBuilder.matcher(HttpMethod.GET, "/v3/api-docs/**"),
                        matcherBuilder.matcher(HttpMethod.GET, "/swagger-ui.html"),
                        matcherBuilder.matcher(HttpMethod.GET, "/swagger-ui/**"),
                        matcherBuilder.matcher("/error"));

        http.cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        ex -> ex.authenticationEntryPoint(entryPoint).accessDeniedHandler(deniedHandler))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(publicEndpoints)
                                        .permitAll()
                                        .requestMatchers("/actuator/**", "/api/v1/admin/**")
                                        .hasRole("PLATFORM_ADMIN")
                                        .anyRequest()
                                        .authenticated());

        BearerTokenResolver defaultResolver = new DefaultBearerTokenResolver();
        BearerTokenResolver apiBearerTokenResolver =
                request ->
                        publicEndpoints.matches(request) ? null : defaultResolver.resolve(request);
        http.oauth2ResourceServer(
                oauth2 ->
                        oauth2.authenticationEntryPoint(entryPoint)
                                .bearerTokenResolver(apiBearerTokenResolver)
                                .jwt(
                                        jwt ->
                                                jwt.decoder(jwtDecoder)
                                                        .jwtAuthenticationConverter(
                                                                jwtConverter)));

        return http.build();
    }

    private static AuthenticationEntryPoint unauthorizedEntryPoint(
            ObjectMapper objectMapper, Clock clock) {
        return (request, response, authException) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            writeProblemDetail(
                    response,
                    request,
                    HttpStatus.UNAUTHORIZED,
                    "Não autenticado",
                    "Token de autenticação ausente ou inválido.",
                    objectMapper,
                    clock);
        };
    }

    private static AccessDeniedHandler forbiddenAccessDeniedHandler(
            ObjectMapper objectMapper, Clock clock) {
        return (request, response, accessDeniedException) ->
                writeProblemDetail(
                        response,
                        ProblemDetailSupport.accessDenied(
                                URI.create(request.getRequestURI()), Instant.now(clock)),
                        objectMapper);
    }

    private static void writeProblemDetail(
            HttpServletResponse response,
            HttpServletRequest request,
            HttpStatus status,
            String title,
            String detail,
            ObjectMapper objectMapper,
            Clock clock)
            throws IOException {
        ProblemDetail problem =
                ProblemDetailSupport.create(
                        status,
                        title,
                        detail,
                        URI.create(request.getRequestURI()),
                        Instant.now(clock));
        writeProblemDetail(response, problem, objectMapper);
    }

    private static void writeProblemDetail(
            HttpServletResponse response,
            ProblemDetail problem,
            ObjectMapper objectMapper)
            throws IOException {
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problem);
    }
}

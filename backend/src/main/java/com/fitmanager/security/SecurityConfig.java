package com.fitmanager.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.common.exception.ProblemDetailSupport;
import com.fitmanager.identity.PasswordProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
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
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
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
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Configuração base de segurança HTTP stateless, codificador BCrypt e autenticação Bearer JWT.
 *
 * <p>Regras granulares por papel/permissão nas rotas de negócio serão aplicadas em AUT-05.
 */
@Configuration
@EnableConfigurationProperties(PasswordProperties.class)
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
        RequestMatcher publicAuthEndpoints =
                new OrRequestMatcher(
                        matcherBuilder.matcher(HttpMethod.POST, "/api/v1/auth/activate"),
                        matcherBuilder.matcher(HttpMethod.POST, "/api/v1/auth/login"));
        RequestMatcher apiEndpoints = matcherBuilder.matcher("/api/v1/**");
        RequestMatcher protectedApiEndpoints =
                new AndRequestMatcher(apiEndpoints, new NegatedRequestMatcher(publicAuthEndpoints));

        http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        ex -> ex.authenticationEntryPoint(entryPoint).accessDeniedHandler(deniedHandler))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(publicAuthEndpoints)
                                        .permitAll()
                                        .requestMatchers(apiEndpoints)
                                        .authenticated()
                                        // Rotas fora de /api/v1/** (/actuator/health, Swagger dev e slices de teste)
                                        // permanecem liberadas até AUT-05.
                                        .anyRequest()
                                        .permitAll());

        BearerTokenResolver defaultResolver = new DefaultBearerTokenResolver();
        BearerTokenResolver apiBearerTokenResolver =
                request ->
                        protectedApiEndpoints.matches(request)
                                ? defaultResolver.resolve(request)
                                : null;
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
                        request,
                        HttpStatus.FORBIDDEN,
                        "Acesso negado",
                        "Acesso negado.",
                        objectMapper,
                        clock);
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

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problem);
    }
}

package com.fitmanager.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.support.IntegrationTest;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Validação ponta a ponta da política CORS configurada sobre /api/v1/** (SEG-05). */
@IntegrationTest
@TestPropertySource(properties = "fitmanager.cors.allowed-origins=http://localhost:5173")
class CorsIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String DISALLOWED_ORIGIN = "https://evil.example";

    @Autowired private MockMvc mockMvc;

    @Test
    void allowsPreflightForConfiguredOriginWithMethodsHeadersMaxAgeAndVary() throws Exception {
        for (String method : new String[] {"GET", "POST", "PUT", "PATCH", "DELETE"}) {
            mockMvc.perform(
                            options("/api/v1/dashboard/summary")
                                    .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                                    .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
                                    .header(
                                            HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                                            "Authorization,X-Academy-Id,Content-Type,Accept,X-Request-Id"))
                    .andExpect(status().isOk())
                    .andExpect(
                            header().string(
                                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
                    .andExpect(
                            header().string(
                                    HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS,
                                    Matchers.containsString(method)))
                    .andExpect(
                            header().string(
                                    HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                                    Matchers.allOf(
                                            Matchers.containsString("Authorization"),
                                            Matchers.containsString("X-Academy-Id"),
                                            Matchers.containsString("Content-Type"),
                                            Matchers.containsString("Accept"),
                                            Matchers.containsString("X-Request-Id"))))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600"))
                    .andExpect(
                            header().string(HttpHeaders.VARY, Matchers.containsString("Origin")))
                    .andExpect(
                            header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        }
    }

    @Test
    void exposesSafeHeadersOnAllowedApiResponsesAndKeepsUnauthorizedSemantics() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(
                        header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
                .andExpect(
                        header().string(
                                HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                                Matchers.allOf(
                                        Matchers.containsString("Location"),
                                        Matchers.containsString("X-Request-Id"))))
                .andExpect(header().string(HttpHeaders.VARY, Matchers.containsString("Origin")))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void blocksDisallowedOriginsAndExcludesNonApiRoutesFromCors() throws Exception {
        mockMvc.perform(
                        options("/api/v1/auth/login")
                                .header(HttpHeaders.ORIGIN, DISALLOWED_ORIGIN)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.ORIGIN, DISALLOWED_ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        mockMvc.perform(get("/actuator/health").header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}

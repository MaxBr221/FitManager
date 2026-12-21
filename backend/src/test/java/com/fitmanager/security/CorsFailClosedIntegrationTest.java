package com.fitmanager.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

/** Valida que a configuração base sem CORS_ALLOWED_ORIGINS opera em modo fail-closed (SEG-05). */
@IntegrationTest
class CorsFailClosedIntegrationTest {

    private static final String ORIGIN = "http://localhost:5173";

    @Autowired private MockMvc mockMvc;

    @Test
    void rejectsCrossOriginPreflightAndOmitsAllowOriginHeaderWhenUnconfigured() throws Exception {
        mockMvc.perform(
                        options("/api/v1/auth/login")
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}

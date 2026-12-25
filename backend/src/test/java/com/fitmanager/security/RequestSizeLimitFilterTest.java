package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@Tag("unit")
class RequestSizeLimitFilterTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void rejectsOversizedContentLengthAndChunkedStreamsWith413ProblemDetail() throws Exception {
        RequestSizeLimitFilter filter = new RequestSizeLimitFilter(64L, objectMapper);

        // 1. Content-Length acima do limite -> 413 sem acionar chain
        MockHttpServletRequest oversizedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        oversizedReq.setContentType(MediaType.APPLICATION_JSON_VALUE);
        oversizedReq.setContent("x".repeat(65).getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse oversizedResp = new MockHttpServletResponse();
        boolean[] chainCalled = {false};
        filter.doFilter(
                oversizedReq,
                oversizedResp,
                (req, res) -> chainCalled[0] = true);
        assertThat(chainCalled[0]).isFalse();
        assertThat(oversizedResp.getStatus()).isEqualTo(413);
        assertThat(oversizedResp.getContentType())
                .startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        // 2. Chunked (getContentLengthLong() == -1) excedendo limite durante leitura -> 413
        byte[] chunkedPayload = "y".repeat(80).getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest chunkedReq =
                new MockHttpServletRequest("POST", "/api/v1/reminders") {
                    @Override
                    public long getContentLengthLong() {
                        return -1L;
                    }
                };
        chunkedReq.setContent(chunkedPayload);
        MockHttpServletResponse chunkedResp = new MockHttpServletResponse();
        FilterChain readingChain =
                (req, res) -> {
                    req.getInputStream().readAllBytes();
                };
        filter.doFilter(chunkedReq, chunkedResp, readingChain);
        assertThat(chunkedResp.getStatus()).isEqualTo(413);

        // 3. Corpo dentro do limite (exatamente 64 bytes) -> passa normalmente
        MockHttpServletRequest validReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        validReq.setContent("z".repeat(64).getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse validResp = new MockHttpServletResponse();
        boolean[] validCalled = {false};
        filter.doFilter(
                validReq,
                validResp,
                (req, res) -> {
                    try {
                        byte[] read = req.getInputStream().readAllBytes();
                        assertThat(read).hasSize(64);
                        validCalled[0] = true;
                    } catch (IOException ex) {
                        throw new RuntimeException(ex);
                    }
                });
        assertThat(validCalled[0]).isTrue();
        assertThat(validResp.getStatus()).isEqualTo(200);
    }
}

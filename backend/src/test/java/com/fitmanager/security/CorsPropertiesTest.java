package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class CorsPropertiesTest {

    @Test
    void allowsEmptyOriginsFailClosedAndNormalizesValidOrigins() {
        CorsProperties empty = new CorsProperties(null);
        assertThat(empty.allowedOrigins()).isEmpty();

        CorsProperties blank = new CorsProperties(List.of(" ", ""));
        assertThat(blank.allowedOrigins()).isEmpty();

        CorsProperties valid =
                new CorsProperties(
                        List.of(
                                " HTTP://LOCALHOST:5173/ ",
                                "https://APP.FitManager.com:443",
                                "http://web.fitmanager.com:80/",
                                "http://localhost:5173"));
        assertThat(valid.allowedOrigins())
                .containsExactly(
                        "http://localhost:5173",
                        "https://app.fitmanager.com",
                        "http://web.fitmanager.com");
    }

    @Test
    void rejectsWildcardsInvalidSchemesPortsPathsQueriesFragmentsAndRedactsUserinfo() {
        assertThatThrownBy(
                        () ->
                                new CorsProperties(
                                        List.of("http://admin:supersecret@localhost:5173")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("supersecret");

        for (String invalidOrigin :
                List.of(
                        "*",
                        "https://*.fitmanager.com",
                        "ftp://localhost:5173",
                        "http://@localhost:5173",
                        "http://localhost:5173//",
                        "http://localhost:5173/api",
                        "http://localhost:5173?",
                        "http://localhost:5173?foo=bar",
                        "http://localhost:5173#",
                        "http://localhost:5173#section",
                        "http://localhost:",
                        "http://localhost:0",
                        "http://localhost:99999",
                        "localhost:5173",
                        "http://")) {
            assertThatThrownBy(() -> new CorsProperties(List.of(invalidOrigin)))
                    .as("Expected origin to be rejected: %s", invalidOrigin)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}

package com.fitmanager.billing;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.UnauthorizedException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WebhookSignatureVerifierTest {

    private static final String SECRET = "fitmanager-test-webhook-secret-32-bytes-minimum!!";
    private static final byte[] BODY = "{\"eventId\":\"evt-1\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void verifiesValidSignatureWithAndWithoutPrefix() {
        BillingProperties props = new BillingProperties(true, "NOOP_SANDBOX", SECRET, 30);
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(props);
        String hex = WebhookSignatureVerifier.computeHex(SECRET, BODY);

        assertThatCode(() -> verifier.verifyOrThrow(BODY, hex)).doesNotThrowAnyException();
        assertThatCode(() -> verifier.verifyOrThrow(BODY, "sha256=" + hex))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsWhenDisabledOrMissingOrInvalidSignature() {
        BillingProperties disabled = new BillingProperties(false, "NOOP_SANDBOX", "", 30);
        assertThatThrownBy(() -> new WebhookSignatureVerifier(disabled).verifyOrThrow(BODY, "abc"))
                .isInstanceOf(UnauthorizedException.class);

        BillingProperties enabled = new BillingProperties(true, "NOOP_SANDBOX", SECRET, 30);
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(enabled);
        assertThatThrownBy(() -> verifier.verifyOrThrow(BODY, null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verifyOrThrow(BODY, "deadbeef"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void billingPropertiesRejectsShortSecretWhenEnabled() {
        assertThatThrownBy(() -> new BillingProperties(true, "NOOP_SANDBOX", "short", 30))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

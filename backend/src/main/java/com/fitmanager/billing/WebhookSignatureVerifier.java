package com.fitmanager.billing;

import com.fitmanager.common.exception.UnauthorizedException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Verifica assinaturas HMAC-SHA256 em tempo constante para webhooks de cobrança (SAAS-06). Opera
 * sempre em modo fail-closed quando {@code webhookSecret} está vazio ou a assinatura diverge.
 */
@Component
public class WebhookSignatureVerifier {

    public static final String SIGNATURE_HEADER = "X-Billing-Signature";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String HEX_PREFIX = "sha256=";

    private final BillingProperties properties;

    public WebhookSignatureVerifier(BillingProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
    }

    public void verifyOrThrow(byte[] rawPayload, String signatureHeader) {
        if (!properties.enabled() || properties.webhookSecret().isBlank()) {
            throw new UnauthorizedException("Webhook de cobrança não está habilitado.");
        }
        if (rawPayload == null || signatureHeader == null || signatureHeader.isBlank()) {
            throw new UnauthorizedException("Assinatura do webhook ausente ou inválida.");
        }
        String normalizedHeader = signatureHeader.trim().toLowerCase(Locale.ROOT);
        if (normalizedHeader.startsWith(HEX_PREFIX)) {
            normalizedHeader = normalizedHeader.substring(HEX_PREFIX.length());
        }
        byte[] expectedBytes = computeHex(properties.webhookSecret(), rawPayload)
                .getBytes(StandardCharsets.UTF_8);
        byte[] providedBytes = normalizedHeader.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedBytes, providedBytes)) {
            throw new UnauthorizedException("Assinatura do webhook ausente ou inválida.");
        }
    }

    public static String computeHex(String secret, byte[] payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(payload);
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Falha ao calcular HMAC-SHA256.", ex);
        }
    }
}

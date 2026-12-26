package com.fitmanager.billing;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receptor público de webhooks de pagamento autenticado exclusivamente por HMAC-SHA256
 * ({@value WebhookSignatureVerifier#SIGNATURE_HEADER}) em modo fail-closed (SAAS-06).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Tag(
        name = "Cobrança — Webhooks",
        description = "Recebimento idempotente de eventos do gateway de pagamento (SAAS-06).")
public class BillingWebhookController {

    private final SubscriptionService subscriptionService;

    public BillingWebhookController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @PostMapping(
            path = "/api/v1/billing/webhooks",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Processar evento de webhook assinado via HMAC-SHA256")
    public BillingWebhookResult handleWebhook(
            @RequestBody byte[] rawPayload,
            @RequestHeader(
                            name = WebhookSignatureVerifier.SIGNATURE_HEADER,
                            required = false)
                    String signatureHeader) {
        return subscriptionService.processWebhook(rawPayload, signatureHeader);
    }
}

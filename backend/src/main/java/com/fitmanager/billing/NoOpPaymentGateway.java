package com.fitmanager.billing;

import java.util.Objects;

/**
 * Implementação padrão sandbox/no-op segura (fail-closed) usada enquanto nenhum gateway externo
 * real está acoplado (SAAS-06, mesmo padrão de {@code NoOpEmailSender} / {@code NOT-03}).
 */
public class NoOpPaymentGateway implements PaymentGateway {

    private final BillingProperties properties;

    public NoOpPaymentGateway(BillingProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
    }

    @Override
    public String providerName() {
        return properties.provider();
    }

    @Override
    public GatewaySubscriptionResult createSubscription(CreateGatewaySubscriptionCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        String externalId = "sbx_" + command.subscriptionId().toString().replace("-", "");
        return new GatewaySubscriptionResult(properties.provider(), externalId, null);
    }
}

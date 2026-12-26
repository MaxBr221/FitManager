package com.fitmanager.billing;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Porta plugável de integração com gateway de pagamento externo (Stripe, Asaas, Mercado Pago ou
 * sandbox local). Nenhuma credencial ou SDK específico vaza para o domínio (SAAS-06).
 */
public interface PaymentGateway {

    String providerName();

    GatewaySubscriptionResult createSubscription(CreateGatewaySubscriptionCommand command);

    record CreateGatewaySubscriptionCommand(
            UUID subscriptionId,
            UUID academyId,
            UUID planId,
            String planCode,
            BigDecimal amountBrl) {}

    record GatewaySubscriptionResult(
            String provider, String externalSubscriptionId, String checkoutUrl) {}
}

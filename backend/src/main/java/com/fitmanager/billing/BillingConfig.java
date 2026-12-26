package com.fitmanager.billing;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registra o gateway sandbox padrão caso nenhum adaptador externo seja fornecido (SAAS-06). */
@Configuration(proxyBeanMethods = false)
public class BillingConfig {

    @Bean
    @ConditionalOnMissingBean(PaymentGateway.class)
    public PaymentGateway defaultPaymentGateway(BillingProperties billingProperties) {
        return new NoOpPaymentGateway(billingProperties);
    }
}

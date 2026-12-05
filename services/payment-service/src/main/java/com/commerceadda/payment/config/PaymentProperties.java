package com.commerceadda.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.payment")
public record PaymentProperties(
        String webhookSecret,
        long reconciliationDelaySeconds,
        long reconciliationIntervalMs,
        int maxReconciliationAttempts
) {
}

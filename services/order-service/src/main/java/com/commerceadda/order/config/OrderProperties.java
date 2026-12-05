package com.commerceadda.order.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.order")
public record OrderProperties(
        BigDecimal taxRate,
        BigDecimal freeShippingThreshold,
        BigDecimal flatShippingFee,
        long idempotencyTtlHours,
        long sagaRecoveryDelaySeconds,
        long sagaRecoveryIntervalMs,
        int sagaMaxRetries
) {
}

package com.commerceadda.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.clients")
public record ClientProperties(
        String catalogUrl,
        String cartUrl,
        String inventoryUrl,
        String identityUrl,
        String paymentUrl,
        int connectTimeoutMs,
        int readTimeoutMs
) {
}

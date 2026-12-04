package com.commerceadda.cart.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.clients")
public record ClientProperties(
        String catalogUrl,
        String inventoryUrl,
        int connectTimeoutMs,
        int readTimeoutMs
) {
}

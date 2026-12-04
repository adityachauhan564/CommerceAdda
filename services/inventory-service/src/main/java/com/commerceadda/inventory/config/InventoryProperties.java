package com.commerceadda.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.inventory")
public record InventoryProperties(
        long reservationTtlSeconds,
        long expiryIntervalMs
) {
}

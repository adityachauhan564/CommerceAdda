package com.commerceadda.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaProperties(
        boolean enabled,
        long retryInitialIntervalMs,
        long retryMaxIntervalMs,
        int retryMaxAttempts
) {
}

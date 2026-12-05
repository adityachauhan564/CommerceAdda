package com.commerceadda.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaProperties(
        boolean enabled,
        long outboxPollIntervalMs,
        int outboxBatchSize,
        long sendTimeoutMs,
        int maxOutboxAttempts,
        long retryInitialIntervalMs,
        long retryMaxIntervalMs,
        int retryMaxAttempts
) {
}

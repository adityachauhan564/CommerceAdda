package com.commerceadda.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notification")
public record NotificationProperties(
        String fromAddress,
        boolean simulateEmailFailure
) {
}

package com.commerceadda.gateway.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.jwt")
public record GatewayJwtProperties(String secret) {
}

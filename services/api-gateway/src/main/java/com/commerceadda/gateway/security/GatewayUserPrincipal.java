package com.commerceadda.gateway.security;

import java.util.Set;
import java.util.UUID;

public record GatewayUserPrincipal(
        UUID userId,
        String email,
        Set<String> roles,
        UUID sellerId
) {
}

package com.commerceadda.inventory.security;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email,
        Set<String> roles,
        UUID sellerId
) {
}

package com.commerceadda.notification.security;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email,
        Set<String> roles,
        UUID sellerId
) {
    public boolean isPrivilegedServiceOrStaff() {
        return roles.contains("ADMIN") || roles.contains("OPERATIONS") || roles.contains("SYSTEM");
    }
}

package com.commerceadda.identity.security;

import com.commerceadda.identity.domain.Role;
import java.util.Set;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email,
        Set<Role> roles,
        UUID sellerId
) {
}

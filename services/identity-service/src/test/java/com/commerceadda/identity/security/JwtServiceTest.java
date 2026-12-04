package com.commerceadda.identity.security;

import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.UserEntity;
import io.jsonwebtoken.JwtException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-for-commerceadda-at-least-32-bytes";

    @Test
    void generatesAndParsesAccessTokenWithRolesAndSellerId() {
        JwtProperties props = new JwtProperties(SECRET, 900_000L, 604_800_000L, "commerceadda_refresh", false, "Lax");
        JwtService jwtService = new JwtService(props);

        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        UserEntity user = new UserEntity();
        user.setId(userId);
        user.setEmail("seller@commerceadda.dev");
        user.setRoles(Set.of(Role.CUSTOMER, Role.SELLER));

        String token = jwtService.generateAccessToken(user, sellerId);
        AuthenticatedUser parsed = jwtService.parseToken(token);

        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.email()).isEqualTo("seller@commerceadda.dev");
        assertThat(parsed.roles()).containsExactlyInAnyOrder(Role.CUSTOMER, Role.SELLER);
        assertThat(parsed.sellerId()).isEqualTo(sellerId);
    }

    @Test
    void rejectsExpiredOrTamperedTokens() {
        JwtService expiredJwtService = new JwtService(
                new JwtProperties(SECRET, -10_000L, 604_800_000L, "commerceadda_refresh", false, "Lax"));
        JwtService verifier = new JwtService(
                new JwtProperties(SECRET, 900_000L, 604_800_000L, "commerceadda_refresh", false, "Lax"));

        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail("user@commerceadda.dev");
        user.setRoles(Set.of(Role.CUSTOMER));

        String expiredToken = expiredJwtService.generateAccessToken(user, null);
        assertThatThrownBy(() -> verifier.parseToken(expiredToken))
                .isInstanceOf(JwtException.class);

        String validToken = verifier.generateAccessToken(user, null);
        String tampered = validToken.substring(0, validToken.length() - 4) + "abcd";
        assertThatThrownBy(() -> verifier.parseToken(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsSecretShorterThan32Bytes() {
        JwtProperties props = new JwtProperties("too-short", 900_000L, 604_800_000L, "commerceadda_refresh", false, "Lax");
        assertThatThrownBy(() -> new JwtService(props))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}

package com.commerceadda.inventory.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "commerceadda-dev-local-jwt-secret-key-at-least-64-chars-long-2026";
    private final JwtService jwtService = new JwtService(new JwtProperties(SECRET));

    @Test
    void parsesValidTokenClaimsWithSellerId() {
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "seller@commerceadda.dev")
                .claim("roles", List.of("CUSTOMER", "SELLER"))
                .claim("sellerId", sellerId.toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        AuthenticatedUser user = jwtService.parseToken(token);

        assertThat(user.userId()).isEqualTo(userId);
        assertThat(user.email()).isEqualTo("seller@commerceadda.dev");
        assertThat(user.roles()).containsExactlyInAnyOrder("CUSTOMER", "SELLER");
        assertThat(user.sellerId()).isEqualTo(sellerId);
    }

    @Test
    void rejectsShortSecretOrTamperedToken() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties("too-short")))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> jwtService.parseToken("not.a.jwt"))
                .isInstanceOf(RuntimeException.class);
    }
}

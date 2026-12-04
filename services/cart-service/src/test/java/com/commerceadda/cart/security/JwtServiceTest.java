package com.commerceadda.cart.security;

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
    void parsesCustomerTokenClaims() {
        UUID userId = UUID.randomUUID();
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "shopper@commerceadda.dev")
                .claim("roles", List.of("CUSTOMER"))
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        AuthenticatedUser user = jwtService.parseToken(token);

        assertThat(user.userId()).isEqualTo(userId);
        assertThat(user.email()).isEqualTo("shopper@commerceadda.dev");
        assertThat(user.roles()).containsExactly("CUSTOMER");
        assertThat(user.sellerId()).isNull();
    }

    @Test
    void rejectsShortSecretAndMalformedToken() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties("short")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> jwtService.parseToken("invalid-jwt"))
                .isInstanceOf(RuntimeException.class);
    }
}

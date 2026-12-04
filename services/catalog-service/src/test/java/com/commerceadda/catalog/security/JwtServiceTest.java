package com.commerceadda.catalog.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "catalog-test-secret-key-for-commerceadda-32bytes";

    @Test
    void parsesValidTokenWithSellerIdAndRoles() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET));
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "vendor@commerceadda.dev")
                .claim("roles", List.of("CUSTOMER", "SELLER"))
                .claim("sellerId", sellerId.toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(key)
                .compact();

        AuthenticatedUser user = jwtService.parseToken(token);
        assertThat(user.userId()).isEqualTo(userId);
        assertThat(user.email()).isEqualTo("vendor@commerceadda.dev");
        assertThat(user.roles()).containsExactlyInAnyOrder("CUSTOMER", "SELLER");
        assertThat(user.sellerId()).isEqualTo(sellerId);
    }

    @Test
    void rejectsTamperedTokenAndShortSecret() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET));
        SecretKey otherKey = Keys.hmacShaKeyFor("wrong-secret-key-for-commerceadda-at-least-32b".getBytes(StandardCharsets.UTF_8));

        String forged = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("SELLER"))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(otherKey)
                .compact();

        assertThatThrownBy(() -> jwtService.parseToken(forged))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> new JwtService(new JwtProperties("too-short")))
                .isInstanceOf(IllegalStateException.class);
    }
}

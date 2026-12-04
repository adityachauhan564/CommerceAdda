package com.commerceadda.gateway.security;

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

class GatewayJwtServiceTest {

    private static final String SECRET = "gateway-test-secret-key-for-commerceadda-32bytes";

    @Test
    void parsesValidTokenWithRolesAndSellerId() {
        GatewayJwtService service = new GatewayJwtService(new GatewayJwtProperties(SECRET));
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "seller@commerceadda.dev")
                .claim("roles", List.of("CUSTOMER", "SELLER"))
                .claim("sellerId", sellerId.toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(key)
                .compact();

        GatewayUserPrincipal principal = service.parseToken(token);
        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.email()).isEqualTo("seller@commerceadda.dev");
        assertThat(principal.roles()).containsExactlyInAnyOrder("CUSTOMER", "SELLER");
        assertThat(principal.sellerId()).isEqualTo(sellerId);
    }

    @Test
    void rejectsTamperedTokenAndShortSecret() {
        GatewayJwtService service = new GatewayJwtService(new GatewayJwtProperties(SECRET));
        SecretKey otherKey = Keys.hmacShaKeyFor("another-secret-key-for-commerceadda-32bytes".getBytes(StandardCharsets.UTF_8));

        String forged = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("ADMIN"))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(otherKey)
                .compact();

        assertThatThrownBy(() -> service.parseToken(forged))
                .isInstanceOf(JwtException.class);

        assertThatThrownBy(() -> new GatewayJwtService(new GatewayJwtProperties("short")))
                .isInstanceOf(IllegalStateException.class);
    }
}

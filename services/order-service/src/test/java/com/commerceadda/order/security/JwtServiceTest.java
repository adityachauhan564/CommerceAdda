package com.commerceadda.order.security;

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

    private static final String SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";
    private final JwtService jwtService = new JwtService(new JwtProperties(SECRET));

    @Test
    void parsesUserTokenAndMintsInternalSystemToken() {
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        String userJwt = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "buyer@commerceadda.dev")
                .claim("roles", List.of("CUSTOMER", "SELLER"))
                .claim("sellerId", sellerId.toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        AuthenticatedUser parsedUser = jwtService.parseToken(userJwt);
        assertThat(parsedUser.userId()).isEqualTo(userId);
        assertThat(parsedUser.roles()).containsExactlyInAnyOrder("CUSTOMER", "SELLER");
        assertThat(parsedUser.sellerId()).isEqualTo(sellerId);

        UUID orderId = UUID.randomUUID();
        String sysToken = jwtService.createInternalSystemToken(orderId);
        AuthenticatedUser sysPrincipal = jwtService.parseToken(sysToken);
        assertThat(sysPrincipal.userId()).isEqualTo(orderId);
        assertThat(sysPrincipal.roles()).containsExactly("SYSTEM");
    }

    @Test
    void rejectsShortSecretAndInvalidToken() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties("short")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> jwtService.parseToken("broken.token"))
                .isInstanceOf(RuntimeException.class);
    }
}

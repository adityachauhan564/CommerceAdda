package com.commerceadda.payment.security;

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
    void parsesSystemAndCustomerJwtClaims() {
        UUID userId = UUID.randomUUID();
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "ops@commerceadda.dev")
                .claim("roles", List.of("OPERATIONS"))
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        AuthenticatedUser parsed = jwtService.parseToken(token);
        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.roles()).containsExactly("OPERATIONS");
        assertThat(parsed.isPrivilegedServiceOrStaff()).isTrue();
    }

    @Test
    void rejectsShortSecretAndInvalidToken() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties("short")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> jwtService.parseToken("invalid.jwt"))
                .isInstanceOf(RuntimeException.class);
    }
}

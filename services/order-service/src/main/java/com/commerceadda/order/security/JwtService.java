package com.commerceadda.order.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        if (properties.secret() == null) {
            throw new IllegalStateException("app.jwt.secret must be configured");
        }
        byte[] keyBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public AuthenticatedUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        UUID userId = UUID.fromString(claims.getSubject());
        String email = claims.get("email", String.class);
        List<?> rawRoles = claims.get("roles", List.class);
        Set<String> roles = rawRoles == null
                ? Set.of()
                : rawRoles.stream().map(Object::toString).collect(Collectors.toSet());

        String sellerIdStr = claims.get("sellerId", String.class);
        UUID sellerId = (sellerIdStr != null && !sellerIdStr.isBlank()) ? UUID.fromString(sellerIdStr) : null;

        return new AuthenticatedUser(userId, email, roles, sellerId);
    }

    public String createInternalSystemToken(UUID subjectId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(subjectId.toString())
                .claim("email", "order-saga@commerceadda.internal")
                .claim("roles", List.of("SYSTEM"))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(signingKey)
                .compact();
    }
}

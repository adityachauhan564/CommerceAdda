package com.commerceadda.identity.security;

import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.UserEntity;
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

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        byte[] keyBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(UserEntity user, UUID sellerId) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(properties.accessExpirationMs());

        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("roles", user.getRoles().stream().map(Enum::name).sorted().toList())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey);

        if (sellerId != null) {
            builder.claim("sellerId", sellerId.toString());
        }
        return builder.compact();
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
        Set<Role> roles = rawRoles == null
                ? Set.of()
                : rawRoles.stream().map(Object::toString).map(Role::valueOf).collect(Collectors.toSet());

        String sellerIdStr = claims.get("sellerId", String.class);
        UUID sellerId = sellerIdStr != null ? UUID.fromString(sellerIdStr) : null;

        return new AuthenticatedUser(userId, email, roles, sellerId);
    }
}

package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.RefreshTokenEntity;
import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.SellerEntity;
import com.commerceadda.identity.domain.SellerStatus;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.RefreshTokenRepository;
import com.commerceadda.identity.repository.SellerRepository;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.security.JwtProperties;
import com.commerceadda.identity.security.JwtService;
import com.commerceadda.identity.security.TokenHashUtil;
import com.commerceadda.identity.web.dto.AuthDtos.AuthResponse;
import com.commerceadda.identity.web.dto.AuthDtos.LoginRequest;
import com.commerceadda.identity.web.dto.AuthDtos.RegisterRequest;
import com.commerceadda.identity.web.dto.AuthDtos.UserSummary;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    public record AuthSessionResult(AuthResponse body, ResponseCookie refreshCookie) {
    }

    private final UserRepository userRepository;
    private final SellerRepository sellerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;

    public AuthService(
            UserRepository userRepository,
            SellerRepository sellerRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties
    ) {
        this.userRepository = userRepository;
        this.sellerRepository = sellerRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public AuthSessionResult registerCustomer(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email is already registered");
        }

        UserEntity user = new UserEntity();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() != null ? request.phone().trim() : null);
        user.setActive(true);
        user.setRoles(Set.of(Role.CUSTOMER));

        UserEntity saved = userRepository.save(user);
        return issueSession(saved, UUID.randomUUID()).session();
    }

    @Transactional
    public AuthSessionResult login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        if (!user.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "User account is deactivated");
        }

        return issueSession(user, UUID.randomUUID()).session();
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthSessionResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token is missing");
        }

        String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null) {
            // Reuse detection: revoke the entire token family immediately
            refreshTokenRepository.revokeFamily(existing.getTokenFamilyId(), now);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token reuse detected; session revoked");
        }
        if (existing.getExpiresAt().isBefore(now)) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token expired");
        }

        UserEntity user = existing.getUser();
        if (!user.isActive()) {
            refreshTokenRepository.revokeFamily(existing.getTokenFamilyId(), now);
            throw new ApiException(HttpStatus.FORBIDDEN, "User account is deactivated");
        }

        IssuedSession rotated = issueSession(user, existing.getTokenFamilyId());
        existing.setRevokedAt(now);
        existing.setReplacedByTokenId(rotated.refreshTokenId());
        refreshTokenRepository.save(existing);
        return rotated.session();
    }

    @Transactional
    public ResponseCookie logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
            refreshTokenRepository.findByTokenHash(tokenHash)
                    .ifPresent(token -> refreshTokenRepository.revokeFamily(token.getTokenFamilyId(), Instant.now()));
        }
        return buildRefreshCookie("", Duration.ZERO);
    }

    private IssuedSession issueSession(UserEntity user, UUID familyId) {
        UUID sellerId = resolveApprovedSellerId(user.getId());
        String accessToken = jwtService.generateAccessToken(user, sellerId);

        String rawRefreshToken = TokenHashUtil.generateOpaqueToken();
        RefreshTokenEntity refreshEntity = new RefreshTokenEntity();
        refreshEntity.setUser(user);
        refreshEntity.setTokenHash(TokenHashUtil.sha256Hex(rawRefreshToken));
        refreshEntity.setTokenFamilyId(familyId);
        refreshEntity.setExpiresAt(Instant.now().plusMillis(jwtProperties.refreshExpirationMs()));
        RefreshTokenEntity savedToken = refreshTokenRepository.save(refreshEntity);

        ResponseCookie cookie = buildRefreshCookie(
                rawRefreshToken,
                Duration.ofMillis(jwtProperties.refreshExpirationMs())
        );

        AuthResponse body = new AuthResponse(
                accessToken,
                "Bearer",
                jwtProperties.accessExpirationMs() / 1000L,
                new UserSummary(
                        user.getId(),
                        user.getEmail(),
                        user.getFullName(),
                        user.getPhone(),
                        Set.copyOf(user.getRoles()),
                        sellerId
                )
        );
        return new IssuedSession(new AuthSessionResult(body, cookie), savedToken.getId());
    }

    private record IssuedSession(AuthSessionResult session, UUID refreshTokenId) {
    }

    private UUID resolveApprovedSellerId(UUID userId) {
        return sellerRepository.findByUserId(userId)
                .filter(seller -> seller.getStatus() == SellerStatus.APPROVED)
                .map(SellerEntity::getId)
                .orElse(null);
    }

    private ResponseCookie buildRefreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(jwtProperties.cookieName(), value)
                .httpOnly(true)
                .secure(jwtProperties.cookieSecure())
                .sameSite(jwtProperties.cookieSameSite())
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
    }
}

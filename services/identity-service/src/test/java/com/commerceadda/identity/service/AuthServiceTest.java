package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.RefreshTokenEntity;
import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.RefreshTokenRepository;
import com.commerceadda.identity.repository.SellerRepository;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.security.JwtProperties;
import com.commerceadda.identity.security.JwtService;
import com.commerceadda.identity.security.TokenHashUtil;
import com.commerceadda.identity.web.dto.AuthDtos.LoginRequest;
import com.commerceadda.identity.web.dto.AuthDtos.RegisterRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private SellerRepository sellerRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(10);
        JwtProperties props = new JwtProperties(
                "test-secret-key-for-commerceadda-at-least-32-bytes",
                900_000L,
                604_800_000L,
                "commerceadda_refresh",
                false,
                "Lax"
        );
        JwtService jwtService = new JwtService(props);
        authService = new AuthService(
                userRepository,
                sellerRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtService,
                props
        );
    }

    @Test
    void registerCustomerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("alice@commerceadda.dev")).thenReturn(true);

        var request = new RegisterRequest("Alice@commerceadda.dev", "Password123!", "Alice", null);
        assertThatThrownBy(() -> authService.registerCustomer(request))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void loginRejectsWrongPasswordAndDeactivatedUser() {
        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail("bob@commerceadda.dev");
        user.setPasswordHash(passwordEncoder.encode("SecretPass1!"));
        user.setActive(false);
        user.setRoles(Set.of(Role.CUSTOMER));

        when(userRepository.findByEmailIgnoreCase("bob@commerceadda.dev")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("bob@commerceadda.dev", "WrongPass")))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThatThrownBy(() -> authService.login(new LoginRequest("bob@commerceadda.dev", "SecretPass1!")))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void refreshRotatesTokenAndDetectsReuseAttack() {
        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail("carol@commerceadda.dev");
        user.setFullName("Carol");
        user.setActive(true);
        user.setRoles(Set.of(Role.CUSTOMER));

        UUID familyId = UUID.randomUUID();
        String rawToken = "opaque-refresh-token";
        RefreshTokenEntity activeToken = new RefreshTokenEntity();
        activeToken.setId(UUID.randomUUID());
        activeToken.setUser(user);
        activeToken.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        activeToken.setTokenFamilyId(familyId);
        activeToken.setExpiresAt(Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(activeToken));
        when(sellerRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(refreshTokenRepository.save(any(RefreshTokenEntity.class))).thenAnswer(inv -> {
            RefreshTokenEntity entity = inv.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(UUID.randomUUID());
            }
            return entity;
        });

        AuthService.AuthSessionResult rotated = authService.refresh(rawToken);
        assertThat(rotated.body().accessToken()).isNotBlank();
        assertThat(activeToken.getRevokedAt()).isNotNull();
        assertThat(activeToken.getReplacedByTokenId()).isNotNull();

        // Replaying the already-revoked token must revoke the whole family
        assertThatThrownBy(() -> authService.refresh(rawToken))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        verify(refreshTokenRepository).revokeFamily(eq(familyId), any(Instant.class));
    }

    @Test
    void logoutRevokesFamilyAndClearsCookie() {
        UUID familyId = UUID.randomUUID();
        RefreshTokenEntity token = new RefreshTokenEntity();
        token.setTokenFamilyId(familyId);
        String raw = "logout-token";
        when(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(raw))).thenReturn(Optional.of(token));

        var cleared = authService.logout(raw);
        assertThat(cleared.getMaxAge().isZero()).isTrue();
        assertThat(cleared.getValue()).isEmpty();
        verify(refreshTokenRepository).revokeFamily(eq(familyId), any(Instant.class));
    }
}

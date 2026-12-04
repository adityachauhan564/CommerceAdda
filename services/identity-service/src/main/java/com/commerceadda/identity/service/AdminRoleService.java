package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.RefreshTokenRepository;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.web.dto.IdentityDtos.UserProfileResponse;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminRoleService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    public AdminRoleService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Transactional(readOnly = true)
    public Page<UserProfileResponse> listUsers(Pageable pageable) {
        return userRepository.findAll(pageable).map(UserProfileService::toResponse);
    }

    @Transactional
    public UserProfileResponse updateUserRoles(UUID targetUserId, Set<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one role is required");
        }
        UserEntity user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        user.setRoles(new HashSet<>(roles));
        UserEntity saved = userRepository.save(user);
        // Revoke active refresh tokens when roles change so new permissions take effect cleanly
        refreshTokenRepository.revokeAllForUser(targetUserId, Instant.now());
        return UserProfileService.toResponse(saved);
    }
}

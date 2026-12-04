package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.web.dto.IdentityDtos.UpdateProfileRequest;
import com.commerceadda.identity.web.dto.IdentityDtos.UserProfileResponse;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private final UserRepository userRepository;

    public UserProfileService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        UserEntity user = findUserOrThrow(userId);
        return toResponse(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        UserEntity user = findUserOrThrow(userId);
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() != null ? request.phone().trim() : null);
        return toResponse(userRepository.save(user));
    }

    private UserEntity findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public static UserProfileResponse toResponse(UserEntity user) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.isActive(),
                Set.copyOf(user.getRoles()),
                user.getCreatedAt()
        );
    }
}

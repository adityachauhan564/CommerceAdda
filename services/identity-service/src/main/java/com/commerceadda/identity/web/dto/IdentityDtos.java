package com.commerceadda.identity.web.dto;

import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.SellerStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class IdentityDtos {

    private IdentityDtos() {
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 150) String fullName,
            @Size(max = 30) String phone
    ) {
    }

    public record UserProfileResponse(
            UUID id,
            String email,
            String fullName,
            String phone,
            boolean active,
            Set<Role> roles,
            Instant createdAt
    ) {
    }

    public record AddressRequest(
            @NotBlank @Size(max = 64) String label,
            @NotBlank @Size(max = 150) String recipientName,
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 255) String line1,
            @Size(max = 255) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 20) String postalCode,
            @NotBlank @Size(max = 80) String country,
            boolean isDefault
    ) {
    }

    public record AddressResponse(
            UUID id,
            String label,
            String recipientName,
            String phone,
            String line1,
            String line2,
            String city,
            String state,
            String postalCode,
            String country,
            boolean isDefault
    ) {
    }

    public record SellerRegisterRequest(
            @NotBlank @Size(max = 150) String storeName,
            @NotBlank @Pattern(regexp = "^[a-z0-9-]+$", message = "storeSlug must contain lowercase letters, numbers, and hyphens")
            @Size(min = 3, max = 160) String storeSlug,
            @Size(max = 64) String taxId,
            @NotBlank @Email @Size(max = 255) String supportEmail
    ) {
    }

    public record SellerStatusUpdateRequest(
            @NotNull SellerStatus status,
            @Size(max = 500) String rejectionReason
    ) {
    }

    public record SellerResponse(
            UUID id,
            UUID userId,
            String storeName,
            String storeSlug,
            String taxId,
            String supportEmail,
            SellerStatus status,
            String rejectionReason,
            Instant reviewedAt,
            Instant createdAt
    ) {
    }

    public record UpdateUserRolesRequest(
            @NotEmpty Set<Role> roles
    ) {
    }
}

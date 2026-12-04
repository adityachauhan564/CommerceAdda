package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.SellerEntity;
import com.commerceadda.identity.domain.SellerStatus;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.RefreshTokenRepository;
import com.commerceadda.identity.repository.SellerRepository;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerRegisterRequest;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerResponse;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerStatusUpdateRequest;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SellerService {

    private final SellerRepository sellerRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    public SellerService(
            SellerRepository sellerRepository,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository
    ) {
        this.sellerRepository = sellerRepository;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Transactional
    public SellerResponse registerSeller(UUID userId, SellerRegisterRequest request) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (sellerRepository.existsByUserId(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Seller profile already exists for this user");
        }
        String normalizedSlug = request.storeSlug().trim().toLowerCase(Locale.ROOT);
        if (sellerRepository.existsByStoreSlugIgnoreCase(normalizedSlug)) {
            throw new ApiException(HttpStatus.CONFLICT, "Store slug is already in use");
        }

        SellerEntity seller = new SellerEntity();
        seller.setUser(user);
        seller.setStoreName(request.storeName().trim());
        seller.setStoreSlug(normalizedSlug);
        seller.setTaxId(request.taxId() != null ? request.taxId().trim() : null);
        seller.setSupportEmail(request.supportEmail().trim().toLowerCase(Locale.ROOT));
        seller.setStatus(SellerStatus.PENDING_APPROVAL);

        return toResponse(sellerRepository.save(seller));
    }

    @Transactional(readOnly = true)
    public SellerResponse getMySellerProfile(UUID userId) {
        SellerEntity seller = sellerRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Seller profile not found"));
        return toResponse(seller);
    }

    @Transactional(readOnly = true)
    public void validateSellerOwnership(UUID userId, UUID sellerId) {
        SellerEntity seller = sellerRepository.findById(sellerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Seller not found"));
        if (!seller.getUser().getId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this seller account");
        }
        if (seller.getStatus() != SellerStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Seller account is not approved");
        }
    }

    @Transactional(readOnly = true)
    public Page<SellerResponse> listSellers(SellerStatus status, Pageable pageable) {
        Page<SellerEntity> page = status != null
                ? sellerRepository.findByStatus(status, pageable)
                : sellerRepository.findAll(pageable);
        return page.map(this::toResponse);
    }

    @Transactional
    public SellerResponse updateSellerStatus(UUID sellerId, UUID reviewerId, SellerStatusUpdateRequest request) {
        SellerEntity seller = sellerRepository.findById(sellerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Seller not found"));

        if (request.status() == SellerStatus.PENDING_APPROVAL) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Seller status cannot be set back to PENDING_APPROVAL");
        }
        if ((request.status() == SellerStatus.REJECTED || request.status() == SellerStatus.SUSPENDED)
                && (request.rejectionReason() == null || request.rejectionReason().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Rejection or suspension reason is required");
        }

        seller.setStatus(request.status());
        seller.setRejectionReason(request.status() == SellerStatus.APPROVED
                ? null
                : (request.rejectionReason() != null ? request.rejectionReason().trim() : null));
        seller.setReviewedBy(reviewerId);
        seller.setReviewedAt(Instant.now());

        UserEntity user = seller.getUser();
        if (request.status() == SellerStatus.APPROVED) {
            user.getRoles().add(Role.SELLER);
        } else if (request.status() == SellerStatus.REJECTED || request.status() == SellerStatus.SUSPENDED) {
            user.getRoles().remove(Role.SELLER);
        }
        userRepository.save(user);
        // Revoke active refresh tokens so updated seller role/status takes effect on next token refresh
        refreshTokenRepository.revokeAllForUser(user.getId(), Instant.now());

        return toResponse(sellerRepository.save(seller));
    }

    private SellerResponse toResponse(SellerEntity seller) {
        return new SellerResponse(
                seller.getId(),
                seller.getUser().getId(),
                seller.getStoreName(),
                seller.getStoreSlug(),
                seller.getTaxId(),
                seller.getSupportEmail(),
                seller.getStatus(),
                seller.getRejectionReason(),
                seller.getReviewedAt(),
                seller.getCreatedAt()
        );
    }
}

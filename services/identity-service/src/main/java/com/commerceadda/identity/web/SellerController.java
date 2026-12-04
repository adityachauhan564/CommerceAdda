package com.commerceadda.identity.web;

import com.commerceadda.identity.domain.SellerStatus;
import com.commerceadda.identity.security.AuthenticatedUser;
import com.commerceadda.identity.service.SellerService;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerRegisterRequest;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerResponse;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerStatusUpdateRequest;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SellerController {

    private final SellerService sellerService;

    public SellerController(SellerService sellerService) {
        this.sellerService = sellerService;
    }

    @PostMapping("/api/v1/sellers/register")
    public ResponseEntity<SellerResponse> registerSeller(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody SellerRegisterRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sellerService.registerSeller(user.userId(), request));
    }

    @GetMapping("/api/v1/sellers/me")
    public ResponseEntity<SellerResponse> getMySellerProfile(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(sellerService.getMySellerProfile(user.userId()));
    }

    @GetMapping("/api/v1/sellers/{sellerId}/ownership-check")
    public ResponseEntity<Map<String, Object>> verifySellerOwnership(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID sellerId
    ) {
        sellerService.validateSellerOwnership(user.userId(), sellerId);
        return ResponseEntity.ok(Map.of(
                "sellerId", sellerId,
                "userId", user.userId(),
                "approved", true
        ));
    }

    @GetMapping("/api/v1/admin/sellers")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS')")
    public ResponseEntity<Page<SellerResponse>> listSellers(
            @RequestParam(required = false) SellerStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(sellerService.listSellers(status, pageable));
    }

    @PatchMapping("/api/v1/admin/sellers/{sellerId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS')")
    public ResponseEntity<SellerResponse> updateSellerStatus(
            @AuthenticationPrincipal AuthenticatedUser reviewer,
            @PathVariable UUID sellerId,
            @Valid @RequestBody SellerStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(sellerService.updateSellerStatus(sellerId, reviewer.userId(), request));
    }
}

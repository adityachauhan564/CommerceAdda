package com.commerceadda.inventory.web;

import com.commerceadda.inventory.security.AuthenticatedUser;
import com.commerceadda.inventory.service.InventoryService;
import com.commerceadda.inventory.web.dto.InventoryDtos.AdjustStockRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.InventoryAvailabilityResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.StockMovementResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.UpsertInventoryRequest;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/inventory")
@PreAuthorize("hasRole('SELLER')")
public class SellerInventoryController {

    private final InventoryService inventoryService;

    public SellerInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public ResponseEntity<Page<InventoryAvailabilityResponse>> listMyInventory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(inventoryService.listSellerInventory(user.sellerId(), pageable));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<InventoryAvailabilityResponse> initializeProductStock(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @Valid @RequestBody UpsertInventoryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inventoryService.initializeProductStock(user.sellerId(), user.userId(), productId, request));
    }

    @PatchMapping("/{productId}/stock")
    public ResponseEntity<InventoryAvailabilityResponse> adjustProductStock(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @Valid @RequestBody AdjustStockRequest request
    ) {
        return ResponseEntity.ok(
                inventoryService.adjustSellerStock(user.sellerId(), user.userId(), productId, request));
    }

    @GetMapping("/{productId}/movements")
    public ResponseEntity<Page<StockMovementResponse>> listMovements(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(inventoryService.listSellerMovements(user.sellerId(), productId, pageable));
    }
}

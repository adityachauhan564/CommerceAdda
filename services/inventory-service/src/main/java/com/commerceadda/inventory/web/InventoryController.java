package com.commerceadda.inventory.web;

import com.commerceadda.inventory.service.InventoryReservationService;
import com.commerceadda.inventory.service.InventoryService;
import com.commerceadda.inventory.web.dto.InventoryDtos.InventoryAvailabilityResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.OrderReservationResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReleaseStockRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReserveStockRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;
    private final InventoryReservationService reservationService;

    public InventoryController(
            InventoryService inventoryService,
            InventoryReservationService reservationService
    ) {
        this.inventoryService = inventoryService;
        this.reservationService = reservationService;
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<InventoryAvailabilityResponse> getProductAvailability(@PathVariable UUID productId) {
        return ResponseEntity.ok(inventoryService.getAvailability(productId));
    }

    @GetMapping("/availability")
    public ResponseEntity<List<InventoryAvailabilityResponse>> getAvailabilityBatch(
            @RequestParam List<UUID> productIds
    ) {
        return ResponseEntity.ok(inventoryService.getAvailabilityBatch(productIds));
    }

    @PostMapping("/reservations")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM')")
    public ResponseEntity<OrderReservationResponse> reserveStock(
            @Valid @RequestBody ReserveStockRequest request
    ) {
        return ResponseEntity.ok(reservationService.reserveStock(request));
    }

    @PostMapping("/reservations/{orderId}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM')")
    public ResponseEntity<OrderReservationResponse> confirmReservations(@PathVariable UUID orderId) {
        return ResponseEntity.ok(reservationService.confirmOrderReservations(orderId));
    }

    @PostMapping("/reservations/{orderId}/release")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM')")
    public ResponseEntity<OrderReservationResponse> releaseReservations(
            @PathVariable UUID orderId,
            @Valid @RequestBody(required = false) ReleaseStockRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(reservationService.releaseOrderReservations(orderId, reason));
    }
}

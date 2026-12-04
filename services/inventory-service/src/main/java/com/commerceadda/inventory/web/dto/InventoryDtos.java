package com.commerceadda.inventory.web.dto;

import com.commerceadda.inventory.domain.MovementType;
import com.commerceadda.inventory.domain.ReservationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record InventoryAvailabilityResponse(
            UUID productId,
            UUID sellerId,
            String sku,
            int availableQty,
            int reservedQty,
            boolean inStock
    ) {
    }

    public record UpsertInventoryRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "sku may contain letters, numbers, underscores, and hyphens")
            @Size(min = 2, max = 64) String sku,
            @Min(0) int initialAvailableQty
    ) {
    }

    public record AdjustStockRequest(
            int delta,
            @NotBlank @Size(max = 255) String reason
    ) {
    }

    public record StockMovementResponse(
            UUID id,
            UUID inventoryItemId,
            UUID orderId,
            MovementType movementType,
            int quantityDelta,
            int reservedDelta,
            String reason,
            UUID createdBy,
            Instant createdAt
    ) {
    }

    public record ReservationLineRequest(
            @NotNull UUID productId,
            @Min(1) int quantity
    ) {
    }

    public record ReserveStockRequest(
            @NotNull UUID orderId,
            @NotEmpty @Valid List<ReservationLineRequest> items
    ) {
    }

    public record ReleaseStockRequest(
            @Size(max = 255) String reason
    ) {
    }

    public record ReservationItemResponse(
            UUID id,
            UUID orderId,
            UUID productId,
            int quantity,
            ReservationStatus status,
            Instant expiresAt
    ) {
    }

    public record OrderReservationResponse(
            UUID orderId,
            List<ReservationItemResponse> reservations
    ) {
    }
}

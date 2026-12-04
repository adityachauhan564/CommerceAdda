package com.commerceadda.cart.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CartDtos {

    private CartDtos() {
    }

    public record AddCartItemRequest(
            @NotNull UUID productId,
            @Min(1) @Max(99) int quantity
    ) {
    }

    public record UpdateCartItemRequest(
            @Min(1) @Max(99) int quantity
    ) {
    }

    public record CartItemResponse(
            UUID productId,
            UUID sellerId,
            String sku,
            String title,
            String slug,
            String imageUrl,
            BigDecimal unitPrice,
            String currency,
            int quantity,
            int availableQty,
            boolean inStock,
            boolean availableForCheckout,
            BigDecimal lineTotal
    ) {
    }

    public record SellerCartGroup(
            UUID sellerId,
            BigDecimal subtotal,
            List<CartItemResponse> items
    ) {
    }

    public record CartResponse(
            UUID cartId,
            UUID userId,
            String currency,
            int totalItems,
            int totalQuantity,
            BigDecimal grandTotal,
            List<SellerCartGroup> sellerGroups,
            List<CartItemResponse> items,
            Instant updatedAt
    ) {
    }

    public record CartValidationIssue(
            UUID productId,
            String code,
            String message,
            int requestedQty,
            int availableQty
    ) {
    }

    public record CartValidationResponse(
            boolean valid,
            CartResponse cart,
            List<CartValidationIssue> issues
    ) {
    }
}

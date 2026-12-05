package com.commerceadda.contracts.events;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Versioned (v1) domain event payloads shared across CommerceAdda producers and consumers.
 */
public final class MarketplaceEvents {

    private MarketplaceEvents() {
    }

    public record OrderLineItemPayload(
            UUID productId,
            UUID sellerId,
            String sku,
            String title,
            int quantity,
            BigDecimal unitPrice
    ) {
    }

    public record OrderCreatedPayload(
            UUID orderId,
            UUID userId,
            String orderNumber,
            BigDecimal totalAmount,
            String currency,
            List<OrderLineItemPayload> items
    ) {
    }

    public record InventoryReservedPayload(
            UUID orderId
    ) {
    }

    public record InventoryRejectedPayload(
            UUID orderId,
            String reason
    ) {
    }

    public record InventoryReleaseRequestedPayload(
            UUID orderId,
            String reason
    ) {
    }

    public record PaymentInitiatedPayload(
            UUID orderId,
            UUID userId,
            BigDecimal amount,
            String currency,
            String paymentMethod
    ) {
    }

    public record PaymentSucceededPayload(
            UUID paymentId,
            UUID orderId,
            UUID userId,
            String providerReference,
            BigDecimal amount,
            String currency
    ) {
    }

    public record PaymentFailedPayload(
            UUID paymentId,
            UUID orderId,
            UUID userId,
            String reason
    ) {
    }

    public record PaymentRefundedPayload(
            UUID paymentId,
            UUID orderId,
            UUID userId,
            String refundReference,
            String reason
    ) {
    }

    public record OrderConfirmedPayload(
            UUID orderId,
            UUID userId,
            String orderNumber,
            BigDecimal totalAmount,
            String currency
    ) {
    }

    public record OrderCancelledPayload(
            UUID orderId,
            UUID userId,
            String orderNumber,
            String reason
    ) {
    }

    public record NotificationRequestedPayload(
            UUID userId,
            UUID orderId,
            String template,
            String subject,
            String message,
            String recipientEmail
    ) {
    }
}

package com.commerceadda.order.web.dto;

import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.domain.SagaStatus;
import com.commerceadda.order.domain.SagaStep;
import com.commerceadda.order.domain.SubOrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record ShippingAddressInput(
            @NotBlank @Size(max = 64) String label,
            @NotBlank @Size(max = 150) String recipientName,
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 255) String line1,
            @Size(max = 255) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 20) String postalCode,
            @NotBlank @Size(max = 80) String country
    ) {
    }

    public record CheckoutItemInput(
            @NotNull UUID productId,
            @Min(1) @Max(99) int quantity
    ) {
    }

    public record CheckoutRequest(
            UUID shippingAddressId,
            @Valid ShippingAddressInput shippingAddress,
            @Valid List<CheckoutItemInput> items,
            @NotBlank @Pattern(regexp = "CARD|UPI|NET_BANKING|COD", message = "Unsupported paymentMethod")
            String paymentMethod,
            @Size(max = 32) String simulatedPaymentOutcome
    ) {
    }

    public record CancelOrderRequest(
            @Size(max = 500) String reason
    ) {
    }

    public record UpdateSubOrderStatusRequest(
            @NotNull SubOrderStatus status,
            @Size(max = 100) String trackingNumber,
            @Size(max = 80) String carrier
    ) {
    }

    public record ShippingAddressSnapshotResponse(
            String label,
            String recipientName,
            String phone,
            String line1,
            String line2,
            String city,
            String state,
            String postalCode,
            String country
    ) {
    }

    public record OrderItemResponse(
            UUID id,
            UUID productId,
            UUID sellerId,
            String sku,
            String title,
            String slug,
            String imageUrl,
            BigDecimal unitPrice,
            String currency,
            int quantity,
            BigDecimal lineTotal
    ) {
    }

    public record SellerSubOrderResponse(
            UUID id,
            UUID orderId,
            UUID sellerId,
            String subOrderNumber,
            SubOrderStatus status,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            String trackingNumber,
            String carrier,
            List<OrderItemResponse> items,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record OrderStatusHistoryResponse(
            UUID id,
            OrderStatus fromStatus,
            OrderStatus toStatus,
            String reason,
            UUID actorId,
            Instant createdAt
    ) {
    }

    public record SagaStateResponse(
            SagaStep currentStep,
            SagaStatus status,
            String failureReason,
            int retryCount,
            Instant nextRetryAt
    ) {
    }

    public record OrderResponse(
            UUID id,
            String orderNumber,
            UUID userId,
            OrderStatus status,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            ShippingAddressSnapshotResponse shippingAddress,
            String paymentMethod,
            String paymentReference,
            String correlationId,
            String cancellationReason,
            List<SellerSubOrderResponse> sellerSubOrders,
            List<OrderStatusHistoryResponse> statusHistory,
            SagaStateResponse saga,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}

package com.commerceadda.payment.web.dto;

import com.commerceadda.payment.domain.AttemptType;
import com.commerceadda.payment.domain.PaymentStatus;
import com.commerceadda.payment.domain.WebhookStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record PaymentIntentRequest(
            @NotNull UUID orderId,
            @NotNull UUID userId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code") String currency,
            @NotBlank @Size(max = 32) String paymentMethod,
            @Size(max = 32) String simulatedOutcome
    ) {
    }

    public record RefundRequest(
            @Size(max = 255) String reason
    ) {
    }

    public record ReconcilePaymentRequest(
            PaymentStatus resolvedOutcome,
            @Size(max = 255) String reason
    ) {
    }

    public record WebhookPayload(
            @NotBlank @Size(max = 128) String providerEventId,
            @NotBlank @Size(max = 64) String eventType,
            UUID orderId,
            @Size(max = 128) String providerReference,
            @Size(max = 500) String failureReason
    ) {
    }

    public record PaymentAttemptResponse(
            UUID id,
            int attemptNumber,
            AttemptType attemptType,
            PaymentStatus outcome,
            String providerReference,
            String responseCode,
            String message,
            Instant createdAt
    ) {
    }

    public record PaymentResponse(
            UUID paymentId,
            UUID orderId,
            UUID userId,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            PaymentStatus status,
            String providerReference,
            String failureReason,
            String idempotencyKey,
            int reconciliationAttempts,
            Instant nextReconciliationAt,
            String refundReference,
            Instant refundedAt,
            String correlationId,
            List<PaymentAttemptResponse> attempts,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record WebhookAckResponse(
            String providerEventId,
            String eventType,
            WebhookStatus webhookStatus,
            UUID paymentId,
            PaymentStatus paymentStatus
    ) {
    }
}

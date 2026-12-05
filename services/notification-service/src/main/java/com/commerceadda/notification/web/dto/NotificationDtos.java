package com.commerceadda.notification.web.dto;

import com.commerceadda.notification.domain.NotificationCategory;
import com.commerceadda.notification.domain.NotificationChannel;
import com.commerceadda.notification.domain.NotificationEntity;
import com.commerceadda.notification.domain.NotificationPreferenceEntity;
import com.commerceadda.notification.domain.NotificationStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationResponse(
            UUID id,
            UUID userId,
            UUID orderId,
            String eventType,
            NotificationCategory category,
            NotificationChannel channel,
            String template,
            String title,
            String message,
            String recipientEmail,
            NotificationStatus status,
            boolean read,
            Instant readAt,
            String errorMessage,
            String correlationId,
            Instant createdAt,
            Instant sentAt
    ) {
        public static NotificationResponse from(NotificationEntity entity) {
            return new NotificationResponse(
                    entity.getId(),
                    entity.getUserId(),
                    entity.getOrderId(),
                    entity.getEventType(),
                    entity.getCategory(),
                    entity.getChannel(),
                    entity.getTemplate(),
                    entity.getTitle(),
                    entity.getMessage(),
                    entity.getRecipientEmail(),
                    entity.getStatus(),
                    entity.getReadAt() != null,
                    entity.getReadAt(),
                    entity.getErrorMessage(),
                    entity.getCorrelationId(),
                    entity.getCreatedAt(),
                    entity.getSentAt()
            );
        }
    }

    public record NotificationPreferenceResponse(
            UUID userId,
            boolean inAppEnabled,
            boolean emailEnabled,
            boolean orderUpdatesEnabled,
            boolean paymentUpdatesEnabled,
            boolean marketingEnabled,
            String overrideEmail,
            Instant updatedAt
    ) {
        public static NotificationPreferenceResponse from(NotificationPreferenceEntity entity) {
            return new NotificationPreferenceResponse(
                    entity.getUserId(),
                    entity.isInAppEnabled(),
                    entity.isEmailEnabled(),
                    entity.isOrderUpdatesEnabled(),
                    entity.isPaymentUpdatesEnabled(),
                    entity.isMarketingEnabled(),
                    entity.getOverrideEmail(),
                    entity.getUpdatedAt()
            );
        }
    }

    public record UpdatePreferenceRequest(
            boolean inAppEnabled,
            boolean emailEnabled,
            boolean orderUpdatesEnabled,
            boolean paymentUpdatesEnabled,
            boolean marketingEnabled,
            @Email(message = "overrideEmail must be a valid email address")
            @Size(max = 255)
            String overrideEmail
    ) {
    }

    public record AdminSendNotificationRequest(
            @NotNull UUID userId,
            UUID orderId,
            @NotNull NotificationCategory category,
            @NotBlank @Size(max = 100) String template,
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 2000) String message,
            @Email @Size(max = 255) String recipientEmail
    ) {
    }

    public record UnreadCountResponse(long unreadCount) {
    }

    public record MarkAllReadResponse(int updatedCount) {
    }

    public record PageResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}

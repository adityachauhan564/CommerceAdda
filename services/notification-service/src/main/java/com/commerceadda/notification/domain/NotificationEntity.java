package com.commerceadda.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class NotificationEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "event_id", length = 120)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationChannel channel;

    @Column(nullable = false, length = 100)
    private String template;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "recipient_email", length = 255)
    private String recipientEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationStatus status;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "correlation_id", length = 120)
    private String correlationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected NotificationEntity() {
    }

    public NotificationEntity(
            UUID id,
            UUID userId,
            UUID orderId,
            String eventId,
            String eventType,
            NotificationCategory category,
            NotificationChannel channel,
            String template,
            String title,
            String message,
            String recipientEmail,
            NotificationStatus status,
            String correlationId,
            Instant createdAt,
            Instant sentAt
    ) {
        this.id = id;
        this.userId = userId;
        this.orderId = orderId;
        this.eventId = eventId;
        this.eventType = eventType;
        this.category = category;
        this.channel = channel;
        this.template = template;
        this.title = title;
        this.message = message;
        this.recipientEmail = recipientEmail;
        this.status = status;
        this.correlationId = correlationId;
        this.createdAt = createdAt;
        this.sentAt = sentAt;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getOrderId() { return orderId; }
    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public NotificationCategory getCategory() { return category; }
    public NotificationChannel getChannel() { return channel; }
    public String getTemplate() { return template; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getRecipientEmail() { return recipientEmail; }
    public NotificationStatus getStatus() { return status; }
    public Instant getReadAt() { return readAt; }
    public String getErrorMessage() { return errorMessage; }
    public String getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }

    public void markSent(Instant sentAt) {
        this.status = NotificationStatus.SENT;
        this.sentAt = sentAt;
        this.errorMessage = null;
    }

    public void markFailed(String errorMessage) {
        this.status = NotificationStatus.FAILED;
        this.errorMessage = errorMessage;
    }

    public void markRead(Instant readAt) {
        if (this.readAt == null) {
            this.readAt = readAt;
        }
    }
}

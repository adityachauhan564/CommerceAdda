package com.commerceadda.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreferenceEntity {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled;

    @Column(name = "order_updates_enabled", nullable = false)
    private boolean orderUpdatesEnabled;

    @Column(name = "payment_updates_enabled", nullable = false)
    private boolean paymentUpdatesEnabled;

    @Column(name = "marketing_enabled", nullable = false)
    private boolean marketingEnabled;

    @Column(name = "override_email", length = 255)
    private String overrideEmail;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreferenceEntity() {
    }

    public static NotificationPreferenceEntity defaultsFor(UUID userId, Instant now) {
        NotificationPreferenceEntity entity = new NotificationPreferenceEntity();
        entity.userId = userId;
        entity.inAppEnabled = true;
        entity.emailEnabled = true;
        entity.orderUpdatesEnabled = true;
        entity.paymentUpdatesEnabled = true;
        entity.marketingEnabled = false;
        entity.updatedAt = now;
        return entity;
    }

    public boolean allowsCategory(NotificationCategory category) {
        return switch (category) {
            case ORDER -> orderUpdatesEnabled;
            case PAYMENT -> paymentUpdatesEnabled;
            case MARKETING -> marketingEnabled;
            case SYSTEM -> true;
        };
    }

    public void update(
            boolean inAppEnabled,
            boolean emailEnabled,
            boolean orderUpdatesEnabled,
            boolean paymentUpdatesEnabled,
            boolean marketingEnabled,
            String overrideEmail,
            Instant updatedAt
    ) {
        this.inAppEnabled = inAppEnabled;
        this.emailEnabled = emailEnabled;
        this.orderUpdatesEnabled = orderUpdatesEnabled;
        this.paymentUpdatesEnabled = paymentUpdatesEnabled;
        this.marketingEnabled = marketingEnabled;
        this.overrideEmail = (overrideEmail == null || overrideEmail.isBlank()) ? null : overrideEmail.trim();
        this.updatedAt = updatedAt;
    }

    public UUID getUserId() { return userId; }
    public boolean isInAppEnabled() { return inAppEnabled; }
    public boolean isEmailEnabled() { return emailEnabled; }
    public boolean isOrderUpdatesEnabled() { return orderUpdatesEnabled; }
    public boolean isPaymentUpdatesEnabled() { return paymentUpdatesEnabled; }
    public boolean isMarketingEnabled() { return marketingEnabled; }
    public String getOverrideEmail() { return overrideEmail; }
    public Instant getUpdatedAt() { return updatedAt; }
}

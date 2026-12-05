package com.commerceadda.contracts.events;

/**
 * Canonical domain event type identifiers (v1).
 */
public final class EventTypes {

    public static final int CURRENT_VERSION = 1;

    public static final String ORDER_CREATED = "order.created";
    public static final String INVENTORY_RESERVED = "inventory.reserved";
    public static final String INVENTORY_REJECTED = "inventory.rejected";
    public static final String INVENTORY_RELEASE_REQUESTED = "inventory.release.requested";
    public static final String PAYMENT_INITIATED = "payment.initiated";
    public static final String PAYMENT_SUCCEEDED = "payment.succeeded";
    public static final String PAYMENT_FAILED = "payment.failed";
    public static final String PAYMENT_REFUNDED = "payment.refunded";
    public static final String ORDER_CONFIRMED = "order.confirmed";
    public static final String ORDER_CANCELLED = "order.cancelled";
    public static final String NOTIFICATION_REQUESTED = "notification.requested";

    private EventTypes() {
    }
}

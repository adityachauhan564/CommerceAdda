package com.commerceadda.contracts.events;

/**
 * Canonical Kafka topic names and helper mappings for CommerceAdda.
 */
public final class KafkaTopics {

    public static final String ORDER_CREATED = "commerceadda.order.created";
    public static final String INVENTORY_RESERVED = "commerceadda.inventory.reserved";
    public static final String INVENTORY_REJECTED = "commerceadda.inventory.rejected";
    public static final String INVENTORY_RELEASE_REQUESTED = "commerceadda.inventory.release-requested";
    public static final String PAYMENT_INITIATED = "commerceadda.payment.initiated";
    public static final String PAYMENT_SUCCEEDED = "commerceadda.payment.succeeded";
    public static final String PAYMENT_FAILED = "commerceadda.payment.failed";
    public static final String PAYMENT_REFUNDED = "commerceadda.payment.refunded";
    public static final String ORDER_CONFIRMED = "commerceadda.order.confirmed";
    public static final String ORDER_CANCELLED = "commerceadda.order.cancelled";
    public static final String NOTIFICATION_REQUESTED = "commerceadda.notification.requested";
    public static final String DLQ_SUFFIX = ".dlq";

    private KafkaTopics() {
    }

    public static String dlqTopic(String topic) {
        return topic + DLQ_SUFFIX;
    }

    public static String topicForEventType(String eventType) {
        return switch (eventType) {
            case EventTypes.ORDER_CREATED -> ORDER_CREATED;
            case EventTypes.INVENTORY_RESERVED -> INVENTORY_RESERVED;
            case EventTypes.INVENTORY_REJECTED -> INVENTORY_REJECTED;
            case EventTypes.INVENTORY_RELEASE_REQUESTED -> INVENTORY_RELEASE_REQUESTED;
            case EventTypes.PAYMENT_INITIATED -> PAYMENT_INITIATED;
            case EventTypes.PAYMENT_SUCCEEDED -> PAYMENT_SUCCEEDED;
            case EventTypes.PAYMENT_FAILED -> PAYMENT_FAILED;
            case EventTypes.PAYMENT_REFUNDED -> PAYMENT_REFUNDED;
            case EventTypes.ORDER_CONFIRMED -> ORDER_CONFIRMED;
            case EventTypes.ORDER_CANCELLED -> ORDER_CANCELLED;
            case EventTypes.NOTIFICATION_REQUESTED -> NOTIFICATION_REQUESTED;
            default -> throw new IllegalArgumentException("Unknown eventType: " + eventType);
        };
    }
}

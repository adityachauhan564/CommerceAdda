package com.commerceadda.notification.kafka;

import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.NotificationRequestedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderCancelledPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderConfirmedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentFailedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentRefundedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentSucceededPayload;
import com.commerceadda.notification.domain.NotificationCategory;
import com.commerceadda.notification.service.NotificationService;
import com.commerceadda.notification.service.NotificationService.DispatchCommand;
import com.commerceadda.notification.service.NotificationService.DispatchResult;
import com.commerceadda.notification.web.CorrelationIdFilter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;
import java.util.function.Function;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class NotificationKafkaConsumer {

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final Counter consumedCounter;
    private final Counter duplicateCounter;

    public NotificationKafkaConsumer(
            NotificationService notificationService,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry
    ) {
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.consumedCounter = Counter.builder("commerceadda.kafka.consumed.total")
                .tag("service", NotificationService.CONSUMER_GROUP)
                .register(meterRegistry);
        this.duplicateCounter = Counter.builder("commerceadda.kafka.duplicate.total")
                .tag("service", NotificationService.CONSUMER_GROUP)
                .register(meterRegistry);
    }

    @KafkaListener(topics = KafkaTopics.ORDER_CONFIRMED, groupId = NotificationService.CONSUMER_GROUP)
    public void onOrderConfirmed(String message) {
        handleEvent(message, new TypeReference<EventEnvelope<OrderConfirmedPayload>>() {}, envelope -> {
            OrderConfirmedPayload p = requirePayload(envelope.payload(), "order.confirmed");
            if (p.userId() == null) {
                throw new IllegalArgumentException("order.confirmed payload missing userId");
            }
            return new DispatchCommand(
                    envelope.eventId(),
                    envelope.eventType(),
                    p.userId(),
                    p.orderId(),
                    NotificationCategory.ORDER,
                    "ORDER_CONFIRMED",
                    "Order Confirmed: " + p.orderNumber(),
                    "Your order " + p.orderNumber() + " totaling " + p.totalAmount() + " " + p.currency() + " has been confirmed.",
                    null,
                    envelope.correlationId()
            );
        });
    }

    @KafkaListener(topics = KafkaTopics.ORDER_CANCELLED, groupId = NotificationService.CONSUMER_GROUP)
    public void onOrderCancelled(String message) {
        handleEvent(message, new TypeReference<EventEnvelope<OrderCancelledPayload>>() {}, envelope -> {
            OrderCancelledPayload p = requirePayload(envelope.payload(), "order.cancelled");
            if (p.userId() == null) {
                throw new IllegalArgumentException("order.cancelled payload missing userId");
            }
            return new DispatchCommand(
                    envelope.eventId(),
                    envelope.eventType(),
                    p.userId(),
                    p.orderId(),
                    NotificationCategory.ORDER,
                    "ORDER_CANCELLED",
                    "Order Cancelled: " + p.orderNumber(),
                    "Your order " + p.orderNumber() + " was cancelled (" + p.reason() + ").",
                    null,
                    envelope.correlationId()
            );
        });
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_SUCCEEDED, groupId = NotificationService.CONSUMER_GROUP)
    public void onPaymentSucceeded(String message) {
        handleEvent(message, new TypeReference<EventEnvelope<PaymentSucceededPayload>>() {}, envelope -> {
            PaymentSucceededPayload p = requirePayload(envelope.payload(), "payment.succeeded");
            if (p.userId() == null) {
                throw new IllegalArgumentException("payment.succeeded payload missing userId");
            }
            return new DispatchCommand(
                    envelope.eventId(),
                    envelope.eventType(),
                    p.userId(),
                    p.orderId(),
                    NotificationCategory.PAYMENT,
                    "PAYMENT_SUCCEEDED",
                    "Payment Succeeded",
                    "Payment of " + p.amount() + " " + p.currency() + " succeeded (ref: " + p.providerReference() + ").",
                    null,
                    envelope.correlationId()
            );
        });
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_FAILED, groupId = NotificationService.CONSUMER_GROUP)
    public void onPaymentFailed(String message) {
        handleEvent(message, new TypeReference<EventEnvelope<PaymentFailedPayload>>() {}, envelope -> {
            PaymentFailedPayload p = requirePayload(envelope.payload(), "payment.failed");
            if (p.userId() == null) {
                throw new IllegalArgumentException("payment.failed payload missing userId");
            }
            return new DispatchCommand(
                    envelope.eventId(),
                    envelope.eventType(),
                    p.userId(),
                    p.orderId(),
                    NotificationCategory.PAYMENT,
                    "PAYMENT_FAILED",
                    "Payment Failed",
                    "Payment for order " + p.orderId() + " failed (" + p.reason() + ").",
                    null,
                    envelope.correlationId()
            );
        });
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_REFUNDED, groupId = NotificationService.CONSUMER_GROUP)
    public void onPaymentRefunded(String message) {
        handleEvent(message, new TypeReference<EventEnvelope<PaymentRefundedPayload>>() {}, envelope -> {
            PaymentRefundedPayload p = requirePayload(envelope.payload(), "payment.refunded");
            if (p.userId() == null) {
                throw new IllegalArgumentException("payment.refunded payload missing userId");
            }
            return new DispatchCommand(
                    envelope.eventId(),
                    envelope.eventType(),
                    p.userId(),
                    p.orderId(),
                    NotificationCategory.PAYMENT,
                    "PAYMENT_REFUNDED",
                    "Payment Refunded",
                    "Refund processed (ref: " + p.refundReference() + ", reason: " + p.reason() + ").",
                    null,
                    envelope.correlationId()
            );
        });
    }

    @KafkaListener(topics = KafkaTopics.NOTIFICATION_REQUESTED, groupId = NotificationService.CONSUMER_GROUP)
    public void onNotificationRequested(String message) {
        handleEvent(message, new TypeReference<EventEnvelope<NotificationRequestedPayload>>() {}, envelope -> {
            NotificationRequestedPayload p = requirePayload(envelope.payload(), "notification.requested");
            if (p.userId() == null) {
                throw new IllegalArgumentException("notification.requested payload missing userId");
            }
            return new DispatchCommand(
                    envelope.eventId(),
                    envelope.eventType(),
                    p.userId(),
                    p.orderId(),
                    resolveRequestedCategory(p),
                    p.template() != null ? p.template() : "CUSTOM",
                    p.subject() != null ? p.subject() : "Notification",
                    p.message() != null ? p.message() : "",
                    p.recipientEmail(),
                    envelope.correlationId()
            );
        });
    }

    private <T> void handleEvent(
            String message,
            TypeReference<EventEnvelope<T>> typeRef,
            Function<EventEnvelope<T>, DispatchCommand> mapper
    ) {
        EventEnvelope<T> envelope = parseEnvelope(message, typeRef);
        if (envelope.eventId() == null || envelope.eventId().isBlank()) {
            throw new IllegalArgumentException("Kafka event missing eventId");
        }
        DispatchCommand cmd = mapper.apply(envelope);
        String correlationId = envelope.correlationId() != null && !envelope.correlationId().isBlank()
                ? envelope.correlationId()
                : CorrelationConstants.CORRELATION_ID_HEADER;
        MDC.put(CorrelationIdFilter.MDC_KEY, correlationId);
        try {
            DispatchResult result = notificationService.dispatch(cmd, true);
            if (result.duplicate()) {
                duplicateCounter.increment();
            } else {
                consumedCounter.increment();
            }
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    private NotificationCategory resolveRequestedCategory(NotificationRequestedPayload payload) {
        String template = payload.template() != null ? payload.template().toUpperCase(Locale.ROOT) : "";
        if (template.contains("MARKETING") || template.contains("PROMO")) {
            return NotificationCategory.MARKETING;
        }
        if (template.startsWith("PAYMENT")) {
            return NotificationCategory.PAYMENT;
        }
        if (template.startsWith("ORDER") || payload.orderId() != null) {
            return NotificationCategory.ORDER;
        }
        return NotificationCategory.SYSTEM;
    }

    private <T> T requirePayload(T payload, String eventType) {
        if (payload == null) {
            throw new IllegalArgumentException(eventType + " event missing payload");
        }
        return payload;
    }

    private <T> EventEnvelope<T> parseEnvelope(String raw, TypeReference<EventEnvelope<T>> typeRef) {
        try {
            return objectMapper.readValue(raw, typeRef);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Malformed Kafka event payload", ex);
        }
    }
}

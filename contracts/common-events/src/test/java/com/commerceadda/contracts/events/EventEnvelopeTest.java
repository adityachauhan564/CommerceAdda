package com.commerceadda.contracts.events;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventEnvelopeTest {

    @Test
    void createsValidEnvelopeWithGeneratedIdAndTimestamp() {
        var payload = new MarketplaceEvents.OrderConfirmedPayload(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "CA-1234ABCD",
                new BigDecimal("1499.00"),
                "INR"
        );
        EventEnvelope<MarketplaceEvents.OrderConfirmedPayload> envelope =
                EventEnvelope.of(EventTypes.ORDER_CONFIRMED, EventTypes.CURRENT_VERSION, "corr-123", payload);

        assertNotNull(envelope.eventId());
        assertNotNull(envelope.occurredAt());
        assertEquals(EventTypes.ORDER_CONFIRMED, envelope.eventType());
        assertEquals(1, envelope.eventVersion());
        assertEquals("corr-123", envelope.correlationId());
        assertEquals(payload, envelope.payload());
    }

    @Test
    void mapsTopicsAndDlqNamesDeterministicallyAndRejectsInvalidVersion() {
        assertEquals(KafkaTopics.ORDER_CREATED, KafkaTopics.topicForEventType(EventTypes.ORDER_CREATED));
        assertEquals(KafkaTopics.PAYMENT_SUCCEEDED, KafkaTopics.topicForEventType(EventTypes.PAYMENT_SUCCEEDED));
        assertEquals("commerceadda.order.created.dlq", KafkaTopics.dlqTopic(KafkaTopics.ORDER_CREATED));
        assertEquals(List.of().size(), 0);

        assertThrows(IllegalArgumentException.class,
                () -> KafkaTopics.topicForEventType("unknown.event"));
        assertThrows(IllegalArgumentException.class,
                () -> EventEnvelope.of("order.created", 0, "corr-123", "payload"));
    }
}

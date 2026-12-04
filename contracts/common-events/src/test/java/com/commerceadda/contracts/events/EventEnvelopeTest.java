package com.commerceadda.contracts.events;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventEnvelopeTest {

    @Test
    void createsValidEnvelopeWithGeneratedIdAndTimestamp() {
        EventEnvelope<String> envelope = EventEnvelope.of("order.created", 1, "corr-123", "payload");

        assertNotNull(envelope.eventId());
        assertNotNull(envelope.occurredAt());
        assertEquals("order.created", envelope.eventType());
        assertEquals(1, envelope.eventVersion());
        assertEquals("corr-123", envelope.correlationId());
        assertEquals("payload", envelope.payload());
    }

    @Test
    void rejectsInvalidEventVersion() {
        assertThrows(IllegalArgumentException.class,
                () -> EventEnvelope.of("order.created", 0, "corr-123", "payload"));
    }
}

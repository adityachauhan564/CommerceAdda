package com.commerceadda.contracts.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Standard versioned Kafka event envelope for CommerceAdda.
 */
public record EventEnvelope<T>(
        String eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        String correlationId,
        T payload
) {
    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        Objects.requireNonNull(correlationId, "correlationId must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        if (eventVersion < 1) {
            throw new IllegalArgumentException("eventVersion must be >= 1");
        }
    }

    public static <T> EventEnvelope<T> of(String eventType, int eventVersion, String correlationId, T payload) {
        return new EventEnvelope<>(
                UUID.randomUUID().toString(),
                eventType,
                eventVersion,
                Instant.now(),
                correlationId,
                payload
        );
    }
}

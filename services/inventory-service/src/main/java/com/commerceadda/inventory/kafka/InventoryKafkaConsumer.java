package com.commerceadda.inventory.kafka;

import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryRejectedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryReleaseRequestedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryReservedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderCreatedPayload;
import com.commerceadda.inventory.domain.OutboxEventEntity;
import com.commerceadda.inventory.domain.OutboxStatus;
import com.commerceadda.inventory.exception.ApiException;
import com.commerceadda.inventory.repository.OutboxEventRepository;
import com.commerceadda.inventory.repository.ProcessedEventRepository;
import com.commerceadda.inventory.service.InventoryReservationService;
import com.commerceadda.inventory.web.CorrelationIdFilter;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReservationLineRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReserveStockRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class InventoryKafkaConsumer {

    private static final String CONSUMER_GROUP = "inventory-service";

    private final ProcessedEventRepository processedEventRepository;
    private final OutboxEventRepository outboxRepository;
    private final InventoryReservationService reservationService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;
    private final Counter consumedCounter;
    private final Counter duplicateCounter;

    public InventoryKafkaConsumer(
            ProcessedEventRepository processedEventRepository,
            OutboxEventRepository outboxRepository,
            InventoryReservationService reservationService,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.processedEventRepository = processedEventRepository;
        this.outboxRepository = outboxRepository;
        this.reservationService = reservationService;
        this.objectMapper = objectMapper;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.consumedCounter = Counter.builder("commerceadda.kafka.consumed.total")
                .tag("service", CONSUMER_GROUP)
                .register(meterRegistry);
        this.duplicateCounter = Counter.builder("commerceadda.kafka.duplicate.total")
                .tag("service", CONSUMER_GROUP)
                .register(meterRegistry);
    }

    @KafkaListener(topics = KafkaTopics.ORDER_CREATED, groupId = CONSUMER_GROUP)
    public void onOrderCreated(String message) {
        EventEnvelope<OrderCreatedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        OrderCreatedPayload payload = envelope.payload();
        if (payload == null || payload.orderId() == null || payload.items() == null || payload.items().isEmpty()) {
            throw new IllegalArgumentException("order.created payload missing orderId or items");
        }

        MDC.put(CorrelationIdFilter.MDC_KEY,
                envelope.correlationId() != null ? envelope.correlationId() : CorrelationConstants.CORRELATION_ID_HEADER);
        try {
            Boolean alreadyProcessed = readTx.execute(s -> processedEventRepository.existsById(envelope.eventId()));
            if (Boolean.TRUE.equals(alreadyProcessed)) {
                duplicateCounter.increment();
                return;
            }

            List<ReservationLineRequest> lines = payload.items().stream()
                    .map(i -> new ReservationLineRequest(i.productId(), i.quantity()))
                    .toList();

            String rejectionReason = null;
            try {
                reservationService.reserveStock(new ReserveStockRequest(payload.orderId(), lines));
            } catch (ApiException rejected) {
                rejectionReason = rejected.getMessage();
            }

            final String finalRejection = rejectionReason;
            writeTx.executeWithoutResult(status -> {
                int inserted = processedEventRepository.insertIfAbsent(
                        envelope.eventId(), envelope.eventType(), CONSUMER_GROUP, Instant.now());
                if (inserted == 0) {
                    duplicateCounter.increment();
                    return;
                }
                consumedCounter.increment();
                if (finalRejection == null) {
                    appendOutbox(payload.orderId(), EventTypes.INVENTORY_RESERVED, envelope.correlationId(),
                            new InventoryReservedPayload(payload.orderId()));
                } else {
                    appendOutbox(payload.orderId(), EventTypes.INVENTORY_REJECTED, envelope.correlationId(),
                            new InventoryRejectedPayload(payload.orderId(), finalRejection));
                }
            });
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_RELEASE_REQUESTED, groupId = CONSUMER_GROUP)
    public void onInventoryReleaseRequested(String message) {
        EventEnvelope<InventoryReleaseRequestedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        InventoryReleaseRequestedPayload payload = envelope.payload();
        if (payload == null || payload.orderId() == null) {
            throw new IllegalArgumentException("inventory.release.requested missing orderId");
        }

        MDC.put(CorrelationIdFilter.MDC_KEY,
                envelope.correlationId() != null ? envelope.correlationId() : CorrelationConstants.CORRELATION_ID_HEADER);
        try {
            Boolean alreadyProcessed = readTx.execute(s -> processedEventRepository.existsById(envelope.eventId()));
            if (Boolean.TRUE.equals(alreadyProcessed)) {
                duplicateCounter.increment();
                return;
            }

            try {
                reservationService.releaseOrderReservations(payload.orderId(), payload.reason());
            } catch (ApiException ignoredTerminalOrMissing) {
                // Reservation already released/expired or never existed.
            }

            writeTx.executeWithoutResult(status -> {
                int inserted = processedEventRepository.insertIfAbsent(
                        envelope.eventId(), envelope.eventType(), CONSUMER_GROUP, Instant.now());
                if (inserted == 0) {
                    duplicateCounter.increment();
                    return;
                }
                consumedCounter.increment();
            });
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    private <T> EventEnvelope<T> parseEnvelope(String raw, TypeReference<EventEnvelope<T>> typeRef) {
        try {
            return objectMapper.readValue(raw, typeRef);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Malformed Kafka event payload", ex);
        }
    }

    private void appendOutbox(UUID orderId, String eventType, String correlationId, Object payload) {
        OutboxEventEntity outbox = new OutboxEventEntity();
        outbox.setId(UUID.randomUUID());
        outbox.setAggregateType("INVENTORY");
        outbox.setAggregateId(orderId);
        outbox.setEventType(eventType);
        outbox.setTopic(KafkaTopics.topicForEventType(eventType));
        outbox.setPartitionKey(orderId.toString());
        outbox.setCorrelationId(correlationId);
        outbox.setStatus(OutboxStatus.PENDING);
        try {
            outbox.setPayload(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize inventory outbox payload", ex);
        }
        outboxRepository.save(outbox);
    }
}

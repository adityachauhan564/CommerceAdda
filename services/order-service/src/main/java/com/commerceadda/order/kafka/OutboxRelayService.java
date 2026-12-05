package com.commerceadda.order.kafka;

import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.order.config.KafkaProperties;
import com.commerceadda.order.domain.OutboxEventEntity;
import com.commerceadda.order.domain.OutboxStatus;
import com.commerceadda.order.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);

    private final OutboxEventRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final KafkaProperties properties;
    private final TransactionTemplate writeTx;
    private final Counter publishedCounter;
    private final Counter failedCounter;

    public OutboxRelayService(
            OutboxEventRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            KafkaProperties properties,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.publishedCounter = Counter.builder("commerceadda.outbox.published.total")
                .tag("service", "order-service")
                .register(meterRegistry);
        this.failedCounter = Counter.builder("commerceadda.outbox.failed.total")
                .tag("service", "order-service")
                .register(meterRegistry);
        Gauge.builder("commerceadda.outbox.pending.count", outboxRepository,
                repo -> repo.countByStatus(OutboxStatus.PENDING))
                .tag("service", "order-service")
                .register(meterRegistry);
    }

    public int publishPendingBatch() {
        Integer published = writeTx.execute(status -> {
            Instant now = Instant.now();
            List<OutboxEventEntity> batch = outboxRepository.findPendingBatchForUpdate(now, properties.outboxBatchSize());
            if (batch.isEmpty()) {
                return 0;
            }
            int sentCount = 0;
            for (OutboxEventEntity event : batch) {
                if (dispatchSingle(event, now)) {
                    sentCount++;
                }
            }
            outboxRepository.saveAll(batch);
            return sentCount;
        });
        return published != null ? published : 0;
    }

    private boolean dispatchSingle(OutboxEventEntity event, Instant now) {
        String topic = event.getTopic() != null ? event.getTopic() : KafkaTopics.topicForEventType(event.getEventType());
        String key = event.getPartitionKey() != null ? event.getPartitionKey() : event.getAggregateId().toString();
        String correlationId = event.getCorrelationId() != null ? event.getCorrelationId() : "unavailable";

        try {
            JsonNode payloadNode = objectMapper.readTree(event.getPayload());
            EventEnvelope<JsonNode> envelope = new EventEnvelope<>(
                    event.getId().toString(),
                    event.getEventType(),
                    EventTypes.CURRENT_VERSION,
                    event.getCreatedAt() != null ? event.getCreatedAt() : now,
                    correlationId,
                    payloadNode
            );
            String jsonValue = objectMapper.writeValueAsString(envelope);
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, jsonValue);
            record.headers().add(CorrelationConstants.CORRELATION_ID_HEADER, correlationId.getBytes(StandardCharsets.UTF_8));
            record.headers().add("eventId", envelope.eventId().getBytes(StandardCharsets.UTF_8));
            record.headers().add("eventType", envelope.eventType().getBytes(StandardCharsets.UTF_8));
            record.headers().add("eventVersion", String.valueOf(envelope.eventVersion()).getBytes(StandardCharsets.UTF_8));

            kafkaTemplate.send(record).get(properties.sendTimeoutMs(), TimeUnit.MILLISECONDS);
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(Instant.now());
            event.setLastError(null);
            publishedCounter.increment();
            return true;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            int attempts = event.getRetryCount() + 1;
            event.setRetryCount(attempts);
            event.setLastError(truncate(ex.getMessage()));
            if (attempts >= properties.maxOutboxAttempts()) {
                event.setStatus(OutboxStatus.FAILED);
                failedCounter.increment();
                log.error("Outbox event {} permanently failed after {} attempts", event.getId(), attempts, ex);
            } else {
                long backoffSec = 1L << Math.min(attempts, 5);
                event.setNextAttemptAt(Instant.now().plusSeconds(backoffSec));
                log.warn("Outbox event {} dispatch failed (attempt {}), retrying in {}s", event.getId(), attempts, backoffSec);
            }
            return false;
        }
    }

    private String truncate(String msg) {
        if (msg == null) {
            return "Unknown error";
        }
        return msg.length() <= 490 ? msg : msg.substring(0, 490);
    }
}

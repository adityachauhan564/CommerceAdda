package com.commerceadda.order;

import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryReservedPayload;
import com.commerceadda.order.domain.OrderEntity;
import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.domain.OutboxEventEntity;
import com.commerceadda.order.domain.OutboxStatus;
import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SagaStatus;
import com.commerceadda.order.domain.SagaStep;
import com.commerceadda.order.repository.OrderRepository;
import com.commerceadda.order.repository.OutboxEventRepository;
import com.commerceadda.order.repository.ProcessedEventRepository;
import com.commerceadda.order.repository.SagaInstanceRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class OrderKafkaIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @Autowired
    private OutboxEventRepository outboxRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SagaInstanceRepository sagaRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MeterRegistry meterRegistry;

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("app.kafka.enabled", () -> "true");
        registry.add("spring.kafka.listener.auto-startup", () -> "true");
        registry.add("app.kafka.outbox-poll-interval-ms", () -> "250");
        registry.add("app.kafka.retry-initial-interval-ms", () -> "50");
        registry.add("app.kafka.retry-max-interval-ms", () -> "150");
        registry.add("app.kafka.retry-max-attempts", () -> "2");
    }

    @Test
    void outboxRelayPublishesWithOrderIdKeyAndConsumerDeduplicatesAndRoutesPoisonPillToDlq() throws Exception {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        // Persist Order(PENDING) + SagaInstance + PENDING OutboxEvent(ORDER_CREATED)
        OrderEntity order = createPendingOrder(orderId, userId);
        orderRepository.saveAndFlush(order);

        SagaInstanceEntity saga = new SagaInstanceEntity();
        saga.setId(UUID.randomUUID());
        saga.setOrderId(orderId);
        saga.setCurrentStep(SagaStep.INVENTORY_RESERVATION);
        saga.setStatus(SagaStatus.IN_PROGRESS);
        sagaRepository.saveAndFlush(saga);

        OutboxEventEntity outbox = new OutboxEventEntity();
        outbox.setId(UUID.randomUUID());
        outbox.setAggregateType("ORDER");
        outbox.setAggregateId(orderId);
        outbox.setEventType(EventTypes.ORDER_CREATED);
        outbox.setTopic(KafkaTopics.ORDER_CREATED);
        outbox.setPartitionKey(orderId.toString());
        outbox.setCorrelationId("corr-kafka-outbox-1");
        outbox.setStatus(OutboxStatus.PENDING);
        outbox.setPayload(objectMapper.writeValueAsString(Map.of("orderId", orderId)));
        outboxRepository.saveAndFlush(outbox);

        // Verify OutboxRelayScheduler publishes row with key = orderId & X-Correlation-Id header
        List<ConsumerRecord<String, String>> published = consumeRecords(KafkaTopics.ORDER_CREATED, 1, Duration.ofSeconds(20));
        assertThat(published).hasSize(1);
        ConsumerRecord<String, String> record = published.getFirst();
        assertThat(record.key()).isEqualTo(orderId.toString());
        assertThat(new String(record.headers().lastHeader(CorrelationConstants.CORRELATION_ID_HEADER).value()))
                .isEqualTo("corr-kafka-outbox-1");
        JsonNode envelopeNode = objectMapper.readTree(record.value());
        assertThat(envelopeNode.get("eventId").asText()).isEqualTo(outbox.getId().toString());
        assertThat(envelopeNode.get("eventVersion").asInt()).isEqualTo(1);

        awaitCondition(Duration.ofSeconds(10), () ->
                outboxRepository.findById(outbox.getId()).orElseThrow().getStatus() == OutboxStatus.PUBLISHED);

        // Duplicate delivery crash-recovery check: send exact same eventId twice onto INVENTORY_RESERVED
        String dupEventId = UUID.randomUUID().toString();
        String reservedJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                dupEventId,
                EventTypes.INVENTORY_RESERVED,
                1,
                Instant.now(),
                "corr-inv-dup",
                new InventoryReservedPayload(orderId)
        ));
        kafkaTemplate.send(KafkaTopics.INVENTORY_RESERVED, orderId.toString(), reservedJson).get();
        kafkaTemplate.send(KafkaTopics.INVENTORY_RESERVED, orderId.toString(), reservedJson).get();

        awaitCondition(Duration.ofSeconds(15), () ->
                orderRepository.findById(orderId).orElseThrow().getStatus() == OrderStatus.PAYMENT_PENDING
                        && meterRegistry.counter("commerceadda.kafka.duplicate.total", "service", "order-service").count() >= 1.0);

        assertThat(processedEventRepository.existsById(dupEventId)).isTrue();
        long initiatedCount = outboxRepository.findAllByAggregateIdOrderByCreatedAtAsc(orderId).stream()
                .filter(e -> EventTypes.PAYMENT_INITIATED.equals(e.getEventType()))
                .count();
        assertThat(initiatedCount).isEqualTo(1);

        // Poison pill check: malformed JSON routes to commerceadda.payment.succeeded.dlq
        kafkaTemplate.send(KafkaTopics.PAYMENT_SUCCEEDED, orderId.toString(), "{not-valid-json").get();
        List<ConsumerRecord<String, String>> dlq = consumeRecords(
                KafkaTopics.dlqTopic(KafkaTopics.PAYMENT_SUCCEEDED), 1, Duration.ofSeconds(20));
        assertThat(dlq).hasSize(1);
        assertThat(dlq.getFirst().value()).isEqualTo("{not-valid-json");
    }

    private OrderEntity createPendingOrder(UUID orderId, UUID userId) {
        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setOrderNumber("CA-" + orderId.toString().substring(0, 8).toUpperCase());
        order.setUserId(userId);
        order.setStatus(OrderStatus.PENDING);
        order.setCurrency("INR");
        order.setSubtotalAmount(new BigDecimal("1000.00"));
        order.setTaxAmount(new BigDecimal("180.00"));
        order.setShippingAmount(BigDecimal.ZERO.setScale(2));
        order.setTotalAmount(new BigDecimal("1180.00"));
        order.setShippingLabel("Home");
        order.setShippingRecipientName("Test User");
        order.setShippingPhone("9999999999");
        order.setShippingLine1("123 Main");
        order.setShippingCity("Bengaluru");
        order.setShippingState("KA");
        order.setShippingPostalCode("560001");
        order.setShippingCountry("IN");
        order.setPaymentMethod("CARD");
        return order;
    }

    private List<ConsumerRecord<String, String>> consumeRecords(String topic, int minCount, Duration timeout) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "verify-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

        List<ConsumerRecord<String, String>> collected = new ArrayList<>();
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(topic));
            while (System.currentTimeMillis() < deadline && collected.size() < minCount) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(250));
                records.forEach(collected::add);
            }
        }
        return collected;
    }

    private void awaitCondition(Duration timeout, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(100);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }
}

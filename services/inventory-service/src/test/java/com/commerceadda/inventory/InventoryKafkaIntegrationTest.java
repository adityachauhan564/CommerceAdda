package com.commerceadda.inventory;

import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryReleaseRequestedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderCreatedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderLineItemPayload;
import com.commerceadda.inventory.domain.InventoryItemEntity;
import com.commerceadda.inventory.repository.InventoryItemRepository;
import com.commerceadda.inventory.repository.ProcessedEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class InventoryKafkaIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @Autowired
    private InventoryItemRepository itemRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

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
    void reservesReleasesDeduplicatesAndEmitsOutboxEventsOverKafka() throws Exception {
        UUID sellerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        InventoryItemEntity item = new InventoryItemEntity();
        item.setProductId(productId);
        item.setSellerId(sellerId);
        item.setSku("KAFKA-INV-01");
        item.setAvailableQty(5);
        item.setReservedQty(0);
        itemRepository.saveAndFlush(item);

        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String eventId = UUID.randomUUID().toString();
        String createdJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                eventId,
                EventTypes.ORDER_CREATED,
                1,
                Instant.now(),
                "corr-inv-kafka-1",
                new OrderCreatedPayload(orderId, userId, "CA-1122", new BigDecimal("500.00"), "INR",
                        List.of(new OrderLineItemPayload(productId, sellerId, "KAFKA-INV-01", "Widget", 2, new BigDecimal("250.00"))))
        ));

        // Send duplicate event twice -> stock should reserve only 2 units cleanly
        kafkaTemplate.send(KafkaTopics.ORDER_CREATED, orderId.toString(), createdJson).get();
        kafkaTemplate.send(KafkaTopics.ORDER_CREATED, orderId.toString(), createdJson).get();

        awaitCondition(Duration.ofSeconds(15), () -> {
            InventoryItemEntity refreshed = itemRepository.findByProductId(productId).orElseThrow();
            return refreshed.getAvailableQty() == 3
                    && refreshed.getReservedQty() == 2
                    && processedEventRepository.existsById(eventId);
        });
        assertThat(processedEventRepository.existsById(eventId)).isTrue();

        List<ConsumerRecord<String, String>> reservedRecords =
                consumeRecords(KafkaTopics.INVENTORY_RESERVED, 1, Duration.ofSeconds(15));
        assertThat(reservedRecords).hasSize(1);
        assertThat(reservedRecords.getFirst().key()).isEqualTo(orderId.toString());
        JsonNode reservedEnv = objectMapper.readTree(reservedRecords.getFirst().value());
        assertThat(reservedEnv.get("payload").get("orderId").asText()).isEqualTo(orderId.toString());

        // Insufficient stock emits inventory.rejected
        UUID overOrderId = UUID.randomUUID();
        String overJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                UUID.randomUUID().toString(),
                EventTypes.ORDER_CREATED,
                1,
                Instant.now(),
                "corr-inv-reject",
                new OrderCreatedPayload(overOrderId, userId, "CA-1133", new BigDecimal("2500.00"), "INR",
                        List.of(new OrderLineItemPayload(productId, sellerId, "KAFKA-INV-01", "Widget", 10, new BigDecimal("250.00"))))
        ));
        kafkaTemplate.send(KafkaTopics.ORDER_CREATED, overOrderId.toString(), overJson).get();

        List<ConsumerRecord<String, String>> rejectedRecords =
                consumeRecords(KafkaTopics.INVENTORY_REJECTED, 1, Duration.ofSeconds(15));
        assertThat(rejectedRecords).hasSize(1);
        assertThat(rejectedRecords.getFirst().key()).isEqualTo(overOrderId.toString());

        // Compensation release event restores availableQty to 5
        String releaseJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                UUID.randomUUID().toString(),
                EventTypes.INVENTORY_RELEASE_REQUESTED,
                1,
                Instant.now(),
                "corr-inv-release",
                new InventoryReleaseRequestedPayload(orderId, "Payment declined")
        ));
        kafkaTemplate.send(KafkaTopics.INVENTORY_RELEASE_REQUESTED, orderId.toString(), releaseJson).get();

        awaitCondition(Duration.ofSeconds(15), () -> {
            InventoryItemEntity refreshed = itemRepository.findByProductId(productId).orElseThrow();
            return refreshed.getAvailableQty() == 5 && refreshed.getReservedQty() == 0;
        });

        // Poison pill routes to commerceadda.order.created.dlq
        kafkaTemplate.send(KafkaTopics.ORDER_CREATED, orderId.toString(), "bad-json-poison").get();
        List<ConsumerRecord<String, String>> dlq =
                consumeRecords(KafkaTopics.dlqTopic(KafkaTopics.ORDER_CREATED), 1, Duration.ofSeconds(15));
        assertThat(dlq).hasSize(1);
        assertThat(dlq.getFirst().value()).isEqualTo("bad-json-poison");
    }

    private List<ConsumerRecord<String, String>> consumeRecords(String topic, int minCount, Duration timeout) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "verify-inv-" + UUID.randomUUID());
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

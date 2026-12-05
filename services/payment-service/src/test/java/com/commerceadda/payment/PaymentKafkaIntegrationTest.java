package com.commerceadda.payment;

import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentInitiatedPayload;
import com.commerceadda.payment.domain.PaymentStatus;
import com.commerceadda.payment.repository.PaymentRepository;
import com.commerceadda.payment.repository.ProcessedEventRepository;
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
class PaymentKafkaIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @Autowired
    private PaymentRepository paymentRepository;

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
    void processesPaymentInitiatedIdempotentlyPublishesOutboxAndRoutesPoisonPillToDlq() throws Exception {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String eventId = UUID.randomUUID().toString();

        String initiatedJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                eventId,
                EventTypes.PAYMENT_INITIATED,
                1,
                Instant.now(),
                "corr-pay-kafka-1",
                new PaymentInitiatedPayload(orderId, userId, new BigDecimal("1499.00"), "INR", "CARD")
        ));

        kafkaTemplate.send(KafkaTopics.PAYMENT_INITIATED, orderId.toString(), initiatedJson).get();
        kafkaTemplate.send(KafkaTopics.PAYMENT_INITIATED, orderId.toString(), initiatedJson).get();

        awaitCondition(Duration.ofSeconds(15), () ->
                paymentRepository.findByOrderId(orderId)
                        .map(p -> p.getStatus() == PaymentStatus.SUCCEEDED)
                        .orElse(false)
                        && processedEventRepository.existsById(eventId));
        assertThat(processedEventRepository.existsById(eventId)).isTrue();

        List<ConsumerRecord<String, String>> succeeded =
                consumeRecords(KafkaTopics.PAYMENT_SUCCEEDED, 1, Duration.ofSeconds(15));
        assertThat(succeeded).hasSize(1);
        assertThat(succeeded.getFirst().key()).isEqualTo(orderId.toString());
        JsonNode env = objectMapper.readTree(succeeded.getFirst().value());
        assertThat(env.get("payload").get("orderId").asText()).isEqualTo(orderId.toString());

        kafkaTemplate.send(KafkaTopics.PAYMENT_INITIATED, orderId.toString(), "corrupt-payload").get();
        List<ConsumerRecord<String, String>> dlq =
                consumeRecords(KafkaTopics.dlqTopic(KafkaTopics.PAYMENT_INITIATED), 1, Duration.ofSeconds(15));
        assertThat(dlq).hasSize(1);
        assertThat(dlq.getFirst().value()).isEqualTo("corrupt-payload");
    }

    private List<ConsumerRecord<String, String>> consumeRecords(String topic, int minCount, Duration timeout) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "verify-pay-" + UUID.randomUUID());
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

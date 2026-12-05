package com.commerceadda.notification;

import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.NotificationRequestedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderConfirmedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentFailedPayload;
import com.commerceadda.notification.domain.NotificationChannel;
import com.commerceadda.notification.domain.NotificationEntity;
import com.commerceadda.notification.domain.NotificationStatus;
import com.commerceadda.notification.repository.NotificationRepository;
import com.commerceadda.notification.repository.ProcessedEventRepository;
import com.commerceadda.notification.service.LoggingSimulatedEmailSender;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class NotificationKafkaIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private LoggingSimulatedEmailSender emailSender;

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("app.kafka.enabled", () -> "true");
        registry.add("spring.kafka.listener.auto-startup", () -> "true");
        registry.add("app.kafka.retry-initial-interval-ms", () -> "50");
        registry.add("app.kafka.retry-max-interval-ms", () -> "150");
        registry.add("app.kafka.retry-max-attempts", () -> "2");
    }

    @Test
    void consumesEventsIdempotentlyIsolatesEmailFailuresAndRoutesPoisonPillsToDlq() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        // 1. OrderConfirmed event delivered twice -> single IN_APP notification stored idempotently
        String confirmedEventId = UUID.randomUUID().toString();
        String confirmedJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                confirmedEventId,
                EventTypes.ORDER_CONFIRMED,
                1,
                Instant.now(),
                "corr-notif-1",
                new OrderConfirmedPayload(orderId, userId, "CA-5501", new BigDecimal("2499.00"), "INR")
        ));
        kafkaTemplate.send(KafkaTopics.ORDER_CONFIRMED, orderId.toString(), confirmedJson).get();
        kafkaTemplate.send(KafkaTopics.ORDER_CONFIRMED, orderId.toString(), confirmedJson).get();

        awaitCondition(Duration.ofSeconds(15), () -> processedEventRepository.existsById(confirmedEventId));
        NotificationEntity confirmedInApp = notificationRepository
                .findByEventIdAndChannel(confirmedEventId, NotificationChannel.IN_APP)
                .orElseThrow();
        assertThat(confirmedInApp.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(confirmedInApp.getCorrelationId()).isEqualTo("corr-notif-1");

        // 2. PaymentFailed event consumes cleanly
        String paymentFailedEventId = UUID.randomUUID().toString();
        String paymentFailedJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                paymentFailedEventId,
                EventTypes.PAYMENT_FAILED,
                1,
                Instant.now(),
                "corr-notif-2",
                new PaymentFailedPayload(UUID.randomUUID(), orderId, userId, "Card declined")
        ));
        kafkaTemplate.send(KafkaTopics.PAYMENT_FAILED, orderId.toString(), paymentFailedJson).get();
        awaitCondition(Duration.ofSeconds(15), () -> processedEventRepository.existsById(paymentFailedEventId));

        // 3. Simulated SMTP outage on notification.requested:
        //    - IN_APP row still commits ONCE cleanly (NFR-04 isolation)
        //    - EMAIL row marks FAILED without duplicating IN_APP across retries
        //    - Retries exhaust -> routed to commerceadda.notification.requested.dlq
        doThrow(new IllegalStateException("SMTP server unreachable"))
                .when(emailSender)
                .send(any(), eq("fail@commerceadda.dev"), any(), any());

        String failedEmailEventId = UUID.randomUUID().toString();
        String notifRequestedJson = objectMapper.writeValueAsString(new EventEnvelope<>(
                failedEmailEventId,
                EventTypes.NOTIFICATION_REQUESTED,
                1,
                Instant.now(),
                "corr-notif-fail",
                new NotificationRequestedPayload(
                        userId,
                        orderId,
                        "ORDER_SHIPPED",
                        "Dispatch Update",
                        "Order CA-5501 shipped",
                        "fail@commerceadda.dev"
                )
        ));
        kafkaTemplate.send(KafkaTopics.NOTIFICATION_REQUESTED, orderId.toString(), notifRequestedJson).get();

        List<ConsumerRecord<String, String>> notifDlq = consumeRecords(
                KafkaTopics.dlqTopic(KafkaTopics.NOTIFICATION_REQUESTED), 1, Duration.ofSeconds(15));
        assertThat(notifDlq).hasSize(1);
        assertThat(notifDlq.getFirst().value()).contains(failedEmailEventId);

        NotificationEntity inAppDespiteEmailFailure = notificationRepository
                .findByEventIdAndChannel(failedEmailEventId, NotificationChannel.IN_APP)
                .orElseThrow();
        assertThat(inAppDespiteEmailFailure.getStatus()).isEqualTo(NotificationStatus.SENT);

        NotificationEntity emailFailed = notificationRepository
                .findByEventIdAndChannel(failedEmailEventId, NotificationChannel.EMAIL)
                .orElseThrow();
        assertThat(emailFailed.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(emailFailed.getErrorMessage()).contains("SMTP server unreachable");

        // 4. Poison pill routes immediately to order.confirmed.dlq
        kafkaTemplate.send(KafkaTopics.ORDER_CONFIRMED, orderId.toString(), "{not-valid-json").get();
        List<ConsumerRecord<String, String>> orderDlq = consumeRecords(
                KafkaTopics.dlqTopic(KafkaTopics.ORDER_CONFIRMED), 1, Duration.ofSeconds(15));
        assertThat(orderDlq).hasSize(1);
        assertThat(orderDlq.getFirst().value()).isEqualTo("{not-valid-json");
    }

    private List<ConsumerRecord<String, String>> consumeRecords(String topic, int minCount, Duration timeout) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "verify-notification-" + UUID.randomUUID());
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

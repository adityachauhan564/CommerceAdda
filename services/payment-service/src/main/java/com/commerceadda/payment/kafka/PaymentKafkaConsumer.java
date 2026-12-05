package com.commerceadda.payment.kafka;

import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentInitiatedPayload;
import com.commerceadda.payment.repository.ProcessedEventRepository;
import com.commerceadda.payment.security.AuthenticatedUser;
import com.commerceadda.payment.service.PaymentService;
import com.commerceadda.payment.web.CorrelationIdFilter;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentIntentRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class PaymentKafkaConsumer {

    private static final String CONSUMER_GROUP = "payment-service";

    private final ProcessedEventRepository processedEventRepository;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;
    private final Counter consumedCounter;
    private final Counter duplicateCounter;

    public PaymentKafkaConsumer(
            ProcessedEventRepository processedEventRepository,
            PaymentService paymentService,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.processedEventRepository = processedEventRepository;
        this.paymentService = paymentService;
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

    @KafkaListener(topics = KafkaTopics.PAYMENT_INITIATED, groupId = CONSUMER_GROUP)
    public void onPaymentInitiated(String message) {
        EventEnvelope<PaymentInitiatedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        PaymentInitiatedPayload payload = envelope.payload();
        if (payload == null || payload.orderId() == null || payload.userId() == null || payload.amount() == null) {
            throw new IllegalArgumentException("payment.initiated missing required fields");
        }

        MDC.put(CorrelationIdFilter.MDC_KEY,
                envelope.correlationId() != null ? envelope.correlationId() : CorrelationConstants.CORRELATION_ID_HEADER);
        try {
            Boolean alreadyProcessed = readTx.execute(s -> processedEventRepository.existsById(envelope.eventId()));
            if (Boolean.TRUE.equals(alreadyProcessed)) {
                duplicateCounter.increment();
                return;
            }

            AuthenticatedUser systemActor = new AuthenticatedUser(
                    payload.orderId(),
                    "saga@commerceadda.internal",
                    Set.of("SYSTEM"),
                    null
            );
            paymentService.createAndProcessIntent(
                    systemActor,
                    payload.orderId().toString(),
                    new PaymentIntentRequest(
                            payload.orderId(),
                            payload.userId(),
                            payload.amount(),
                            payload.currency() != null ? payload.currency() : "INR",
                            payload.paymentMethod() != null ? payload.paymentMethod() : "CARD",
                            null
                    )
            );

            writeTx.executeWithoutResult(status -> {
                int inserted = processedEventRepository.insertIfAbsent(
                        envelope.eventId(), envelope.eventType(), CONSUMER_GROUP, Instant.now());
                if (inserted == 0) {
                    duplicateCounter.increment();
                } else {
                    consumedCounter.increment();
                }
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
}

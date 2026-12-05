package com.commerceadda.cart.kafka;

import com.commerceadda.cart.repository.ProcessedEventRepository;
import com.commerceadda.cart.service.CartService;
import com.commerceadda.cart.web.CorrelationIdFilter;
import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderConfirmedPayload;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class CartKafkaConsumer {

    private static final String CONSUMER_GROUP = "cart-service";

    private final ProcessedEventRepository processedEventRepository;
    private final CartService cartService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate writeTx;
    private final Counter consumedCounter;
    private final Counter duplicateCounter;

    public CartKafkaConsumer(
            ProcessedEventRepository processedEventRepository,
            CartService cartService,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.processedEventRepository = processedEventRepository;
        this.cartService = cartService;
        this.objectMapper = objectMapper;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.consumedCounter = Counter.builder("commerceadda.kafka.consumed.total")
                .tag("service", CONSUMER_GROUP)
                .register(meterRegistry);
        this.duplicateCounter = Counter.builder("commerceadda.kafka.duplicate.total")
                .tag("service", CONSUMER_GROUP)
                .register(meterRegistry);
    }

    @KafkaListener(topics = KafkaTopics.ORDER_CONFIRMED, groupId = CONSUMER_GROUP)
    public void onOrderConfirmed(String message) {
        EventEnvelope<OrderConfirmedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        OrderConfirmedPayload payload = envelope.payload();
        if (payload == null || payload.userId() == null) {
            throw new IllegalArgumentException("order.confirmed payload missing userId");
        }

        MDC.put(CorrelationIdFilter.MDC_KEY,
                envelope.correlationId() != null ? envelope.correlationId() : CorrelationConstants.CORRELATION_ID_HEADER);
        try {
            writeTx.executeWithoutResult(status -> {
                int inserted = processedEventRepository.insertIfAbsent(
                        envelope.eventId(), envelope.eventType(), CONSUMER_GROUP, Instant.now());
                if (inserted == 0) {
                    duplicateCounter.increment();
                    return;
                }
                consumedCounter.increment();
                cartService.clearCart(payload.userId());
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

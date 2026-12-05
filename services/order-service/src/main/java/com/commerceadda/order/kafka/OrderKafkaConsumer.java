package com.commerceadda.order.kafka;

import com.commerceadda.contracts.events.CorrelationConstants;
import com.commerceadda.contracts.events.EventEnvelope;
import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryRejectedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.InventoryReservedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentFailedPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.PaymentSucceededPayload;
import com.commerceadda.order.domain.OrderEntity;
import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.domain.OrderStatusHistoryEntity;
import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SagaStatus;
import com.commerceadda.order.domain.SagaStep;
import com.commerceadda.order.domain.SellerSubOrderEntity;
import com.commerceadda.order.domain.SubOrderStatus;
import com.commerceadda.order.repository.OrderRepository;
import com.commerceadda.order.repository.OrderStatusHistoryRepository;
import com.commerceadda.order.repository.ProcessedEventRepository;
import com.commerceadda.order.repository.SagaInstanceRepository;
import com.commerceadda.order.repository.SellerSubOrderRepository;
import com.commerceadda.order.service.OrderViewMapper;
import com.commerceadda.order.web.CorrelationIdFilter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class OrderKafkaConsumer {

    private static final String CONSUMER_GROUP = "order-service";

    private final ProcessedEventRepository processedEventRepository;
    private final OrderRepository orderRepository;
    private final SellerSubOrderRepository subOrderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final SagaInstanceRepository sagaRepository;
    private final OrderViewMapper viewMapper;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate writeTx;
    private final Counter consumedCounter;
    private final Counter duplicateCounter;

    public OrderKafkaConsumer(
            ProcessedEventRepository processedEventRepository,
            OrderRepository orderRepository,
            SellerSubOrderRepository subOrderRepository,
            OrderStatusHistoryRepository historyRepository,
            SagaInstanceRepository sagaRepository,
            OrderViewMapper viewMapper,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.processedEventRepository = processedEventRepository;
        this.orderRepository = orderRepository;
        this.subOrderRepository = subOrderRepository;
        this.historyRepository = historyRepository;
        this.sagaRepository = sagaRepository;
        this.viewMapper = viewMapper;
        this.objectMapper = objectMapper;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.consumedCounter = Counter.builder("commerceadda.kafka.consumed.total")
                .tag("service", CONSUMER_GROUP)
                .register(meterRegistry);
        this.duplicateCounter = Counter.builder("commerceadda.kafka.duplicate.total")
                .tag("service", CONSUMER_GROUP)
                .register(meterRegistry);
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_RESERVED, groupId = CONSUMER_GROUP)
    public void onInventoryReserved(String message) {
        EventEnvelope<InventoryReservedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        handleIdempotently(envelope, payload ->
                orderRepository.findById(payload.orderId()).ifPresent(order -> {
                    if (order.getStatus() == OrderStatus.PENDING) {
                        order.setStatus(OrderStatus.PAYMENT_PENDING);
                        orderRepository.save(order);
                        recordHistory(order.getId(), OrderStatus.PENDING, OrderStatus.INVENTORY_RESERVED,
                                "Inventory reserved via Kafka event");
                        recordHistory(order.getId(), OrderStatus.INVENTORY_RESERVED, OrderStatus.PAYMENT_PENDING,
                                "Payment initiated via Kafka Saga");
                        sagaRepository.findByOrderId(order.getId()).ifPresent(saga -> {
                            saga.setCurrentStep(SagaStep.PAYMENT_EXECUTION);
                            saga.setStatus(SagaStatus.IN_PROGRESS);
                            sagaRepository.save(saga);
                        });
                        viewMapper.appendOutboxEvent(order.getId(), EventTypes.PAYMENT_INITIATED,
                                envelope.correlationId(),
                                Map.of("orderId", order.getId(), "userId", order.getUserId(),
                                        "amount", order.getTotalAmount(), "currency", order.getCurrency(),
                                        "paymentMethod", order.getPaymentMethod()));
                    }
                }));
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_REJECTED, groupId = CONSUMER_GROUP)
    public void onInventoryRejected(String message) {
        EventEnvelope<InventoryRejectedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        handleIdempotently(envelope, payload ->
                orderRepository.findById(payload.orderId()).ifPresent(order -> {
                    if (order.getStatus() == OrderStatus.PENDING) {
                        order.setStatus(OrderStatus.CANCELLED);
                        order.setCancellationReason(payload.reason());
                        orderRepository.save(order);
                        cancelSubOrders(order.getId());
                        recordHistory(order.getId(), OrderStatus.PENDING, OrderStatus.CANCELLED, payload.reason());
                        sagaRepository.findByOrderId(order.getId()).ifPresent(saga -> {
                            saga.setCurrentStep(SagaStep.FAILED_CANCELLED);
                            saga.setStatus(SagaStatus.COMPENSATED);
                            saga.setFailureReason(payload.reason());
                            sagaRepository.save(saga);
                        });
                        viewMapper.appendOutboxEvent(order.getId(), EventTypes.ORDER_CANCELLED,
                                envelope.correlationId(),
                                Map.of("orderId", order.getId(), "userId", order.getUserId(),
                                        "orderNumber", order.getOrderNumber(), "reason", payload.reason()));
                    }
                }));
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_SUCCEEDED, groupId = CONSUMER_GROUP)
    public void onPaymentSucceeded(String message) {
        EventEnvelope<PaymentSucceededPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        handleIdempotently(envelope, payload ->
                orderRepository.findById(payload.orderId()).ifPresent(order -> {
                    if (order.getStatus() == OrderStatus.PAYMENT_PENDING
                            || order.getStatus() == OrderStatus.PAYMENT_UNKNOWN) {
                        OrderStatus prev = order.getStatus();
                        order.setStatus(OrderStatus.CONFIRMED);
                        order.setPaymentReference(payload.providerReference());
                        orderRepository.save(order);
                        List<SellerSubOrderEntity> subs =
                                subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(order.getId());
                        subs.forEach(s -> s.setStatus(SubOrderStatus.CONFIRMED));
                        subOrderRepository.saveAll(subs);
                        recordHistory(order.getId(), prev, OrderStatus.CONFIRMED,
                                "Payment succeeded event processed");
                        sagaRepository.findByOrderId(order.getId()).ifPresent(saga -> {
                            saga.setCurrentStep(SagaStep.COMPLETED);
                            saga.setStatus(SagaStatus.COMPLETED);
                            saga.setNextRetryAt(null);
                            saga.setFailureReason(null);
                            sagaRepository.save(saga);
                        });
                        viewMapper.appendOutboxEvent(order.getId(), EventTypes.ORDER_CONFIRMED,
                                envelope.correlationId(),
                                Map.of("orderId", order.getId(), "userId", order.getUserId(),
                                        "orderNumber", order.getOrderNumber(),
                                        "totalAmount", order.getTotalAmount(), "currency", order.getCurrency()));
                    }
                }));
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_FAILED, groupId = CONSUMER_GROUP)
    public void onPaymentFailed(String message) {
        EventEnvelope<PaymentFailedPayload> envelope = parseEnvelope(message, new TypeReference<>() {});
        handleIdempotently(envelope, payload ->
                orderRepository.findById(payload.orderId()).ifPresent(order -> {
                    if (order.getStatus() == OrderStatus.PAYMENT_PENDING
                            || order.getStatus() == OrderStatus.PAYMENT_UNKNOWN) {
                        OrderStatus prev = order.getStatus();
                        order.setStatus(OrderStatus.COMPENSATING);
                        order.setCancellationReason(payload.reason());
                        orderRepository.save(order);
                        recordHistory(order.getId(), prev, OrderStatus.COMPENSATING, payload.reason());
                        sagaRepository.findByOrderId(order.getId()).ifPresent(saga -> {
                            saga.setCurrentStep(SagaStep.COMPENSATION_RELEASE);
                            saga.setStatus(SagaStatus.WAITING_RECOVERY);
                            saga.setFailureReason(payload.reason());
                            sagaRepository.save(saga);
                        });
                        viewMapper.appendOutboxEvent(order.getId(), EventTypes.INVENTORY_RELEASE_REQUESTED,
                                envelope.correlationId(),
                                Map.of("orderId", order.getId(), "reason", payload.reason()));
                    }
                }));
    }

    private <T> EventEnvelope<T> parseEnvelope(String raw, TypeReference<EventEnvelope<T>> typeRef) {
        try {
            return objectMapper.readValue(raw, typeRef);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Malformed Kafka event payload", ex);
        }
    }

    private <T> void handleIdempotently(EventEnvelope<T> envelope, Consumer<T> handler) {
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
                handler.accept(envelope.payload());
            });
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    private void cancelSubOrders(UUID orderId) {
        List<SellerSubOrderEntity> subs = subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
        subs.forEach(s -> s.setStatus(SubOrderStatus.CANCELLED));
        subOrderRepository.saveAll(subs);
    }

    private void recordHistory(UUID orderId, OrderStatus from, OrderStatus to, String reason) {
        OrderStatusHistoryEntity history = new OrderStatusHistoryEntity();
        history.setId(UUID.randomUUID());
        history.setOrderId(orderId);
        history.setFromStatus(from);
        history.setToStatus(to);
        history.setReason(reason);
        historyRepository.save(history);
    }
}

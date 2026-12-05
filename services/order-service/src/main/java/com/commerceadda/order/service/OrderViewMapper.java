package com.commerceadda.order.service;

import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.order.domain.OrderEntity;
import com.commerceadda.order.domain.OrderItemEntity;
import com.commerceadda.order.domain.OrderStatusHistoryEntity;
import com.commerceadda.order.domain.OutboxEventEntity;
import com.commerceadda.order.domain.OutboxStatus;
import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SellerSubOrderEntity;
import com.commerceadda.order.exception.ApiException;
import com.commerceadda.order.repository.OrderItemRepository;
import com.commerceadda.order.repository.OrderRepository;
import com.commerceadda.order.repository.OrderStatusHistoryRepository;
import com.commerceadda.order.repository.OutboxEventRepository;
import com.commerceadda.order.repository.SagaInstanceRepository;
import com.commerceadda.order.repository.SellerSubOrderRepository;
import com.commerceadda.order.web.dto.OrderDtos.OrderItemResponse;
import com.commerceadda.order.web.dto.OrderDtos.OrderResponse;
import com.commerceadda.order.web.dto.OrderDtos.OrderStatusHistoryResponse;
import com.commerceadda.order.web.dto.OrderDtos.SagaStateResponse;
import com.commerceadda.order.web.dto.OrderDtos.SellerSubOrderResponse;
import com.commerceadda.order.web.dto.OrderDtos.ShippingAddressSnapshotResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class OrderViewMapper {

    private final OrderRepository orderRepository;
    private final SellerSubOrderRepository subOrderRepository;
    private final OrderItemRepository itemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final SagaInstanceRepository sagaRepository;
    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OrderViewMapper(
            OrderRepository orderRepository,
            SellerSubOrderRepository subOrderRepository,
            OrderItemRepository itemRepository,
            OrderStatusHistoryRepository historyRepository,
            SagaInstanceRepository sagaRepository,
            OutboxEventRepository outboxRepository,
            ObjectMapper objectMapper
    ) {
        this.orderRepository = orderRepository;
        this.subOrderRepository = subOrderRepository;
        this.itemRepository = itemRepository;
        this.historyRepository = historyRepository;
        this.sagaRepository = sagaRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public OrderResponse loadOrderResponse(UUID orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
        List<SellerSubOrderEntity> subOrders = subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
        List<OrderItemEntity> allItems = itemRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
        List<OrderStatusHistoryEntity> history = historyRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElse(null);

        Map<UUID, List<OrderItemResponse>> itemsBySubOrder = allItems.stream()
                .collect(Collectors.groupingBy(
                        OrderItemEntity::getSellerSubOrderId,
                        Collectors.mapping(this::toItemResponse, Collectors.toList())
                ));

        List<SellerSubOrderResponse> subOrderResponses = subOrders.stream()
                .map(sub -> toSubOrderResponse(sub, itemsBySubOrder.getOrDefault(sub.getId(), List.of())))
                .toList();

        List<OrderStatusHistoryResponse> historyResponses = history.stream()
                .map(h -> new OrderStatusHistoryResponse(
                        h.getId(),
                        h.getFromStatus(),
                        h.getToStatus(),
                        h.getReason(),
                        h.getActorId(),
                        h.getCreatedAt()
                ))
                .toList();

        SagaStateResponse sagaResponse = saga != null
                ? new SagaStateResponse(
                        saga.getCurrentStep(),
                        saga.getStatus(),
                        saga.getFailureReason(),
                        saga.getRetryCount(),
                        saga.getNextRetryAt())
                : null;

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getUserId(),
                order.getStatus(),
                order.getCurrency(),
                order.getSubtotalAmount(),
                order.getTaxAmount(),
                order.getShippingAmount(),
                order.getTotalAmount(),
                new ShippingAddressSnapshotResponse(
                        order.getShippingLabel(),
                        order.getShippingRecipientName(),
                        order.getShippingPhone(),
                        order.getShippingLine1(),
                        order.getShippingLine2(),
                        order.getShippingCity(),
                        order.getShippingState(),
                        order.getShippingPostalCode(),
                        order.getShippingCountry()
                ),
                order.getPaymentMethod(),
                order.getPaymentReference(),
                order.getCorrelationId(),
                order.getCancellationReason(),
                subOrderResponses,
                historyResponses,
                sagaResponse,
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }

    public SellerSubOrderResponse toSubOrderResponse(SellerSubOrderEntity sub, List<OrderItemResponse> items) {
        return new SellerSubOrderResponse(
                sub.getId(),
                sub.getOrderId(),
                sub.getSellerId(),
                sub.getSubOrderNumber(),
                sub.getStatus(),
                sub.getCurrency(),
                sub.getSubtotalAmount(),
                sub.getTaxAmount(),
                sub.getShippingAmount(),
                sub.getTotalAmount(),
                sub.getTrackingNumber(),
                sub.getCarrier(),
                items,
                sub.getCreatedAt(),
                sub.getUpdatedAt()
        );
    }

    public OrderItemResponse toItemResponse(OrderItemEntity item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProductId(),
                item.getSellerId(),
                item.getSku(),
                item.getTitle(),
                item.getSlug(),
                item.getImageUrl(),
                item.getUnitPrice(),
                item.getCurrency(),
                item.getQuantity(),
                item.getLineTotal()
        );
    }

    public void appendOutboxEvent(UUID aggregateId, String eventType, String correlationId, Object payload) {
        OutboxEventEntity event = new OutboxEventEntity();
        event.setId(UUID.randomUUID());
        event.setAggregateType("ORDER");
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setTopic(KafkaTopics.topicForEventType(eventType));
        event.setPartitionKey(aggregateId.toString());
        event.setCorrelationId(correlationId);
        event.setStatus(OutboxStatus.PENDING);
        try {
            event.setPayload(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox payload", ex);
        }
        outboxRepository.save(event);
    }
}

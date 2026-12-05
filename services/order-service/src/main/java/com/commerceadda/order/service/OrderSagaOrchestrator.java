package com.commerceadda.order.service;

import com.commerceadda.contracts.events.EventTypes;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderCancelledPayload;
import com.commerceadda.contracts.events.MarketplaceEvents.OrderConfirmedPayload;
import com.commerceadda.order.client.InventoryClient;
import com.commerceadda.order.client.InventoryClient.ReservationLine;
import com.commerceadda.order.client.InventoryClient.ReservationResult;
import com.commerceadda.order.client.InventoryClient.ReserveOutcome;
import com.commerceadda.order.client.InventoryClient.StepAck;
import com.commerceadda.order.client.PaymentClient;
import com.commerceadda.order.client.PaymentClient.PaymentIntentRequest;
import com.commerceadda.order.client.PaymentClient.PaymentOutcomeStatus;
import com.commerceadda.order.client.PaymentClient.PaymentResult;
import com.commerceadda.order.config.OrderProperties;
import com.commerceadda.order.domain.OrderEntity;
import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.domain.OrderStatusHistoryEntity;
import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SagaStatus;
import com.commerceadda.order.domain.SagaStep;
import com.commerceadda.order.domain.SellerSubOrderEntity;
import com.commerceadda.order.domain.SubOrderStatus;
import com.commerceadda.order.exception.ApiException;
import com.commerceadda.order.repository.OrderRepository;
import com.commerceadda.order.repository.OrderStatusHistoryRepository;
import com.commerceadda.order.repository.SagaInstanceRepository;
import com.commerceadda.order.repository.SellerSubOrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderSagaOrchestrator {

    private final OrderRepository orderRepository;
    private final SellerSubOrderRepository subOrderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final SagaInstanceRepository sagaRepository;
    private final InventoryClient inventoryClient;
    private final PaymentClient paymentClient;
    private final OrderViewMapper viewMapper;
    private final OrderProperties properties;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public OrderSagaOrchestrator(
            OrderRepository orderRepository,
            SellerSubOrderRepository subOrderRepository,
            OrderStatusHistoryRepository historyRepository,
            SagaInstanceRepository sagaRepository,
            InventoryClient inventoryClient,
            PaymentClient paymentClient,
            OrderViewMapper viewMapper,
            OrderProperties properties,
            PlatformTransactionManager transactionManager
    ) {
        this.orderRepository = orderRepository;
        this.subOrderRepository = subOrderRepository;
        this.historyRepository = historyRepository;
        this.sagaRepository = sagaRepository;
        this.inventoryClient = inventoryClient;
        this.paymentClient = paymentClient;
        this.viewMapper = viewMapper;
        this.properties = properties;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    public void executeInitialSaga(
            UUID orderId,
            UUID userId,
            BigDecimal totalAmount,
            String currency,
            String paymentMethod,
            String simulatedOutcome,
            String correlationId,
            List<ReservationLine> lines
    ) {
        // Step 1: Reserve inventory synchronously (outside DB transaction)
        ReservationResult reserveResult = inventoryClient.reserveStock(orderId, lines);
        if (reserveResult.outcome() != ReserveOutcome.RESERVED) {
            writeTx.executeWithoutResult(status ->
                    markRejectedBeforePayment(orderId, userId, correlationId, reserveResult.detail()));
            return;
        }

        // Transition PENDING -> INVENTORY_RESERVED -> PAYMENT_PENDING
        writeTx.executeWithoutResult(status -> markInventoryReservedAndPaymentPending(orderId, userId, correlationId));

        // Step 2: Execute payment synchronously (outside DB transaction)
        PaymentResult paymentResult = paymentClient.processPayment(
                new PaymentIntentRequest(orderId, userId, totalAmount, currency, paymentMethod, simulatedOutcome)
        );
        handlePaymentOutcome(orderId, userId, correlationId, paymentResult, true);
    }

    public int recoverDueSagas(Instant now) {
        List<SagaInstanceEntity> due = readTx.execute(status ->
                sagaRepository.findDueRecoverySagas(
                        SagaStatus.WAITING_RECOVERY,
                        now,
                        properties.sagaMaxRetries(),
                        PageRequest.of(0, 50)
                ));
        if (due == null || due.isEmpty()) {
            return 0;
        }
        int handled = 0;
        for (SagaInstanceEntity saga : due) {
            if (recoverSingleSaga(saga.getOrderId(), null)) {
                handled++;
            }
        }
        return handled;
    }

    public boolean recoverSingleSaga(UUID orderId, UUID actorId) {
        SagaSnapshot snapshot = readTx.execute(status -> {
            OrderEntity order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
            SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Saga not found for order: " + orderId));
            return new SagaSnapshot(
                    order.getId(),
                    order.getStatus(),
                    order.getCorrelationId(),
                    order.getCancellationReason(),
                    saga.getCurrentStep(),
                    saga.getStatus(),
                    saga.getRetryCount()
            );
        });
        if (snapshot == null) {
            return false;
        }

        if (snapshot.sagaStatus() == SagaStatus.COMPLETED || snapshot.sagaStatus() == SagaStatus.COMPENSATED) {
            return false;
        }

        if (snapshot.currentStep() == SagaStep.PAYMENT_RECONCILIATION
                && snapshot.orderStatus() == OrderStatus.PAYMENT_UNKNOWN) {
            PaymentResult reconciliation = paymentClient.getPaymentStatusByOrderId(orderId);
            handlePaymentOutcome(orderId, actorId, snapshot.correlationId(), reconciliation, false);
            return true;
        }

        if (snapshot.currentStep() == SagaStep.COMPENSATION_RELEASE
                && snapshot.orderStatus() == OrderStatus.COMPENSATING) {
            String reason = snapshot.cancellationReason() != null ? snapshot.cancellationReason() : "Saga recovery compensation";
            StepAck released = inventoryClient.releaseReservations(orderId, reason);
            if (released == StepAck.DONE || released == StepAck.CONFLICT) {
                writeTx.executeWithoutResult(status -> finalizeCompensatedCancel(orderId, actorId, snapshot.correlationId(), reason));
            } else {
                writeTx.executeWithoutResult(status -> scheduleRetry(orderId, "Inventory release still failing"));
            }
            return true;
        }

        if (snapshot.currentStep() == SagaStep.ORDER_CONFIRMATION
                && snapshot.orderStatus() == OrderStatus.CONFIRMED) {
            StepAck confirmed = inventoryClient.confirmReservations(orderId);
            if (confirmed == StepAck.DONE || confirmed == StepAck.CONFLICT) {
                writeTx.executeWithoutResult(status -> {
                    SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
                    saga.setCurrentStep(SagaStep.COMPLETED);
                    saga.setStatus(SagaStatus.COMPLETED);
                    saga.setNextRetryAt(null);
                    saga.setFailureReason(null);
                    sagaRepository.save(saga);
                });
            } else {
                writeTx.executeWithoutResult(status -> scheduleRetry(orderId, "Inventory confirm still transient error"));
            }
            return true;
        }

        return false;
    }

    private void handlePaymentOutcome(
            UUID orderId,
            UUID actorId,
            String correlationId,
            PaymentResult paymentResult,
            boolean initialAttempt
    ) {
        if (paymentResult.status() == PaymentOutcomeStatus.SUCCEEDED) {
            StepAck confirmedAck = inventoryClient.confirmReservations(orderId);
            writeTx.executeWithoutResult(status ->
                    markOrderConfirmed(orderId, actorId, correlationId, paymentResult.providerReference(), confirmedAck));
            return;
        }

        if (paymentResult.status() == PaymentOutcomeStatus.FAILED) {
            String reason = paymentResult.reason() != null ? paymentResult.reason() : "Payment declined";
            writeTx.executeWithoutResult(status -> markCompensatingPaymentFailed(orderId, actorId, correlationId, reason));

            StepAck releasedAck = inventoryClient.releaseReservations(orderId, reason);
            if (releasedAck == StepAck.DONE || releasedAck == StepAck.CONFLICT) {
                writeTx.executeWithoutResult(status -> finalizeCompensatedCancel(orderId, actorId, correlationId, reason));
            } else {
                writeTx.executeWithoutResult(status -> scheduleRetry(orderId, "Inventory release transient error after payment failure"));
            }
            return;
        }

        // UNKNOWN outcome: transition to PAYMENT_UNKNOWN (never cancel blindly!) or reschedule backoff retry
        writeTx.executeWithoutResult(status ->
                markOrReschedulePaymentUnknown(orderId, actorId, correlationId, paymentResult.reason(), initialAttempt));
    }

    private void markRejectedBeforePayment(UUID orderId, UUID actorId, String correlationId, String reason) {
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        OrderStatus previous = order.getStatus();
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancellationReason(reason);
        orderRepository.save(order);

        cancelAllSubOrders(orderId);
        recordHistory(orderId, previous, OrderStatus.CANCELLED, reason, actorId);

        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        saga.setCurrentStep(SagaStep.FAILED_CANCELLED);
        saga.setStatus(SagaStatus.COMPENSATED);
        saga.setFailureReason(reason);
        saga.setNextRetryAt(null);
        sagaRepository.save(saga);

        viewMapper.appendOutboxEvent(orderId, EventTypes.INVENTORY_REJECTED, correlationId,
                Map.of("orderId", orderId, "reason", reason));
        viewMapper.appendOutboxEvent(orderId, EventTypes.ORDER_CANCELLED, correlationId,
                new OrderCancelledPayload(orderId, order.getUserId(), order.getOrderNumber(), reason));
    }

    private void markInventoryReservedAndPaymentPending(UUID orderId, UUID actorId, String correlationId) {
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.PAYMENT_PENDING);
        orderRepository.save(order);

        recordHistory(orderId, OrderStatus.PENDING, OrderStatus.INVENTORY_RESERVED, "Inventory reserved cleanly", actorId);
        recordHistory(orderId, OrderStatus.INVENTORY_RESERVED, OrderStatus.PAYMENT_PENDING, "Payment execution started", actorId);

        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        saga.setCurrentStep(SagaStep.PAYMENT_EXECUTION);
        saga.setStatus(SagaStatus.IN_PROGRESS);
        sagaRepository.save(saga);

        viewMapper.appendOutboxEvent(orderId, "inventory.reserved", correlationId, Map.of("orderId", orderId));
        viewMapper.appendOutboxEvent(orderId, "payment.initiated", correlationId,
                Map.of("orderId", orderId, "amount", order.getTotalAmount(), "currency", order.getCurrency()));
    }

    private void markOrderConfirmed(
            UUID orderId,
            UUID actorId,
            String correlationId,
            String paymentReference,
            StepAck confirmAck
    ) {
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        OrderStatus previous = order.getStatus();
        order.setStatus(OrderStatus.CONFIRMED);
        if (paymentReference != null && !paymentReference.isBlank()) {
            order.setPaymentReference(paymentReference);
        }
        orderRepository.save(order);

        List<SellerSubOrderEntity> subOrders = subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
        for (SellerSubOrderEntity subOrder : subOrders) {
            if (subOrder.getStatus() == SubOrderStatus.PENDING) {
                subOrder.setStatus(SubOrderStatus.CONFIRMED);
            }
        }
        subOrderRepository.saveAll(subOrders);

        recordHistory(orderId, previous, OrderStatus.CONFIRMED,
                previous == OrderStatus.PAYMENT_UNKNOWN ? "Payment confirmed via reconciliation" : "Payment captured",
                actorId);

        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        if (confirmAck == StepAck.TRANSIENT_ERROR) {
            saga.setCurrentStep(SagaStep.ORDER_CONFIRMATION);
            saga.setStatus(SagaStatus.WAITING_RECOVERY);
            saga.setNextRetryAt(Instant.now().plusSeconds(properties.sagaRecoveryDelaySeconds()));
            saga.setFailureReason("Inventory confirm pending retry");
        } else {
            saga.setCurrentStep(SagaStep.COMPLETED);
            saga.setStatus(SagaStatus.COMPLETED);
            saga.setNextRetryAt(null);
            saga.setFailureReason(null);
        }
        sagaRepository.save(saga);

        viewMapper.appendOutboxEvent(orderId, "payment.succeeded", correlationId,
                Map.of("orderId", orderId, "paymentReference", paymentReference != null ? paymentReference : ""));
        viewMapper.appendOutboxEvent(orderId, EventTypes.ORDER_CONFIRMED, correlationId,
                new OrderConfirmedPayload(orderId, order.getUserId(), order.getOrderNumber(),
                        order.getTotalAmount(), order.getCurrency()));
    }

    private void markCompensatingPaymentFailed(UUID orderId, UUID actorId, String correlationId, String reason) {
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        OrderStatus previous = order.getStatus();
        order.setStatus(OrderStatus.COMPENSATING);
        order.setCancellationReason(reason);
        orderRepository.save(order);

        recordHistory(orderId, previous, OrderStatus.COMPENSATING, reason, actorId);

        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        saga.setCurrentStep(SagaStep.COMPENSATION_RELEASE);
        saga.setStatus(SagaStatus.IN_PROGRESS);
        saga.setFailureReason(reason);
        sagaRepository.save(saga);

        viewMapper.appendOutboxEvent(orderId, "payment.failed", correlationId,
                Map.of("orderId", orderId, "reason", reason));
    }

    private void finalizeCompensatedCancel(UUID orderId, UUID actorId, String correlationId, String reason) {
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        OrderStatus previous = order.getStatus();
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancellationReason(reason);
        orderRepository.save(order);

        cancelAllSubOrders(orderId);
        recordHistory(orderId, previous, OrderStatus.CANCELLED, "Compensated & cancelled: " + reason, actorId);

        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        saga.setCurrentStep(SagaStep.FAILED_CANCELLED);
        saga.setStatus(SagaStatus.COMPENSATED);
        saga.setNextRetryAt(null);
        saga.setFailureReason(reason);
        sagaRepository.save(saga);

        viewMapper.appendOutboxEvent(orderId, "inventory.release.requested", correlationId,
                Map.of("orderId", orderId, "reason", reason));
        viewMapper.appendOutboxEvent(orderId, "order.cancelled", correlationId,
                Map.of("orderId", orderId, "reason", reason));
    }

    private void markOrReschedulePaymentUnknown(
            UUID orderId,
            UUID actorId,
            String correlationId,
            String reason,
            boolean initialAttempt
    ) {
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        OrderStatus previous = order.getStatus();
        if (previous != OrderStatus.PAYMENT_UNKNOWN) {
            order.setStatus(OrderStatus.PAYMENT_UNKNOWN);
            orderRepository.save(order);
            recordHistory(orderId, previous, OrderStatus.PAYMENT_UNKNOWN,
                    "Payment outcome unknown; scheduled reconciliation: " + reason, actorId);
        }

        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        saga.setCurrentStep(SagaStep.PAYMENT_RECONCILIATION);
        saga.setStatus(SagaStatus.WAITING_RECOVERY);
        saga.setFailureReason(reason);
        if (!initialAttempt) {
            saga.setRetryCount(saga.getRetryCount() + 1);
        }
        saga.setNextRetryAt(computeNextRetryAt(saga.getRetryCount()));
        sagaRepository.save(saga);
    }

    private void scheduleRetry(UUID orderId, String reason) {
        SagaInstanceEntity saga = sagaRepository.findByOrderId(orderId).orElseThrow();
        saga.setStatus(SagaStatus.WAITING_RECOVERY);
        saga.setFailureReason(reason);
        saga.setRetryCount(saga.getRetryCount() + 1);
        saga.setNextRetryAt(computeNextRetryAt(saga.getRetryCount()));
        sagaRepository.save(saga);
    }

    private Instant computeNextRetryAt(int retryCount) {
        long baseSeconds = Math.max(1L, properties.sagaRecoveryDelaySeconds());
        long multiplier = 1L << Math.min(retryCount, 4);
        return Instant.now().plusSeconds(baseSeconds * multiplier);
    }

    private void cancelAllSubOrders(UUID orderId) {
        List<SellerSubOrderEntity> subOrders = subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId);
        for (SellerSubOrderEntity subOrder : subOrders) {
            subOrder.setStatus(SubOrderStatus.CANCELLED);
        }
        subOrderRepository.saveAll(subOrders);
    }

    private void recordHistory(UUID orderId, OrderStatus from, OrderStatus to, String reason, UUID actorId) {
        OrderStatusHistoryEntity entry = new OrderStatusHistoryEntity();
        entry.setId(UUID.randomUUID());
        entry.setOrderId(orderId);
        entry.setFromStatus(from);
        entry.setToStatus(to);
        entry.setReason(reason);
        entry.setActorId(actorId);
        historyRepository.save(entry);
    }

    private record SagaSnapshot(
            UUID orderId,
            OrderStatus orderStatus,
            String correlationId,
            String cancellationReason,
            SagaStep currentStep,
            SagaStatus sagaStatus,
            int retryCount
    ) {
    }
}

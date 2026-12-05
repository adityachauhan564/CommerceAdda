package com.commerceadda.order.service;

import com.commerceadda.order.client.InventoryClient;
import com.commerceadda.order.client.InventoryClient.ReservationLine;
import com.commerceadda.order.client.InventoryClient.ReservationResult;
import com.commerceadda.order.client.InventoryClient.ReserveOutcome;
import com.commerceadda.order.client.InventoryClient.StepAck;
import com.commerceadda.order.client.PaymentClient;
import com.commerceadda.order.client.PaymentClient.PaymentOutcomeStatus;
import com.commerceadda.order.client.PaymentClient.PaymentResult;
import com.commerceadda.order.config.OrderProperties;
import com.commerceadda.order.domain.OrderEntity;
import com.commerceadda.order.domain.OrderStatus;
import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SagaStatus;
import com.commerceadda.order.domain.SagaStep;
import com.commerceadda.order.domain.SellerSubOrderEntity;
import com.commerceadda.order.domain.SubOrderStatus;
import com.commerceadda.order.repository.OrderRepository;
import com.commerceadda.order.repository.OrderStatusHistoryRepository;
import com.commerceadda.order.repository.SagaInstanceRepository;
import com.commerceadda.order.repository.SellerSubOrderRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderSagaUnitTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private SellerSubOrderRepository subOrderRepository;

    @Mock
    private OrderStatusHistoryRepository historyRepository;

    @Mock
    private SagaInstanceRepository sagaRepository;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private PaymentClient paymentClient;

    @Mock
    private OrderViewMapper viewMapper;

    @Mock
    private PlatformTransactionManager transactionManager;

    private OrderSagaOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        OrderProperties props = new OrderProperties(
                new BigDecimal("0.18"),
                new BigDecimal("999.00"),
                new BigDecimal("49.00"),
                24,
                30,
                30000,
                10
        );
        orchestrator = new OrderSagaOrchestrator(
                orderRepository,
                subOrderRepository,
                historyRepository,
                sagaRepository,
                inventoryClient,
                paymentClient,
                viewMapper,
                props,
                transactionManager
        );
    }

    @Test
    void unknownPaymentTransitionsToPaymentUnknownWithoutBlindlyReleasingInventory() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setUserId(userId);
        order.setStatus(OrderStatus.PENDING);
        order.setTotalAmount(new BigDecimal("500.00"));
        order.setCurrency("INR");

        SellerSubOrderEntity subOrder = new SellerSubOrderEntity();
        subOrder.setId(UUID.randomUUID());
        subOrder.setOrderId(orderId);
        subOrder.setStatus(SubOrderStatus.PENDING);

        SagaInstanceEntity saga = new SagaInstanceEntity();
        saga.setId(UUID.randomUUID());
        saga.setOrderId(orderId);
        saga.setCurrentStep(SagaStep.INVENTORY_RESERVATION);
        saga.setStatus(SagaStatus.IN_PROGRESS);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(sagaRepository.findByOrderId(orderId)).thenReturn(Optional.of(saga));
        lenient().when(subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of(subOrder));

        when(inventoryClient.reserveStock(any(), any()))
                .thenReturn(new ReservationResult(ReserveOutcome.RESERVED, "reserved"));
        when(paymentClient.processPayment(any()))
                .thenReturn(new PaymentResult(PaymentOutcomeStatus.UNKNOWN, null, "Read timed out"));

        orchestrator.executeInitialSaga(
                orderId, userId, new BigDecimal("500.00"), "INR", "CARD", null,
                "corr-1", List.of(new ReservationLine(productId, 1))
        );

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAYMENT_UNKNOWN);
        assertThat(subOrder.getStatus()).isEqualTo(SubOrderStatus.PENDING);
        assertThat(saga.getCurrentStep()).isEqualTo(SagaStep.PAYMENT_RECONCILIATION);
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.WAITING_RECOVERY);
        assertThat(saga.getNextRetryAt()).isNotNull();

        verify(inventoryClient, never()).releaseReservations(any(), any());
        verify(inventoryClient, never()).confirmReservations(any());
    }

    @Test
    void recoveryReconciliationHandlesBothConfirmedAndCompensatedOutcomes() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setUserId(userId);
        order.setStatus(OrderStatus.PAYMENT_UNKNOWN);

        SellerSubOrderEntity subOrder = new SellerSubOrderEntity();
        subOrder.setId(UUID.randomUUID());
        subOrder.setOrderId(orderId);
        subOrder.setStatus(SubOrderStatus.PENDING);

        SagaInstanceEntity saga = new SagaInstanceEntity();
        saga.setId(UUID.randomUUID());
        saga.setOrderId(orderId);
        saga.setCurrentStep(SagaStep.PAYMENT_RECONCILIATION);
        saga.setStatus(SagaStatus.WAITING_RECOVERY);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(sagaRepository.findByOrderId(orderId)).thenReturn(Optional.of(saga));
        when(subOrderRepository.findAllByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of(subOrder));

        when(paymentClient.getPaymentStatusByOrderId(orderId))
                .thenReturn(new PaymentResult(PaymentOutcomeStatus.FAILED, "pay_fail", "Card declined asynchronously"));
        when(inventoryClient.releaseReservations(any(), any())).thenReturn(StepAck.DONE);

        boolean recovered = orchestrator.recoverSingleSaga(orderId, null);

        assertThat(recovered).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(subOrder.getStatus()).isEqualTo(SubOrderStatus.CANCELLED);
        assertThat(saga.getCurrentStep()).isEqualTo(SagaStep.FAILED_CANCELLED);
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.COMPENSATED);
        verify(inventoryClient).releaseReservations(any(), any());
    }
}

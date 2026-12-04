package com.commerceadda.inventory.service;

import com.commerceadda.inventory.config.InventoryProperties;
import com.commerceadda.inventory.domain.InventoryItemEntity;
import com.commerceadda.inventory.domain.InventoryReservationEntity;
import com.commerceadda.inventory.domain.MovementType;
import com.commerceadda.inventory.domain.ReservationStatus;
import com.commerceadda.inventory.domain.StockMovementEntity;
import com.commerceadda.inventory.exception.ApiException;
import com.commerceadda.inventory.repository.InventoryItemRepository;
import com.commerceadda.inventory.repository.InventoryReservationRepository;
import com.commerceadda.inventory.repository.StockMovementRepository;
import com.commerceadda.inventory.web.dto.InventoryDtos.AdjustStockRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReservationLineRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReserveStockRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.UpsertInventoryRequest;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceUnitTest {

    @Mock
    private InventoryItemRepository itemRepository;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @Mock
    private StockMovementRepository movementRepository;

    private InventoryService inventoryService;
    private InventoryReservationService reservationService;

    @BeforeEach
    void setUp() {
        inventoryService = new InventoryService(itemRepository, movementRepository);
        TransactionTemplate txTemplate = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(mock(TransactionStatus.class));
            }
        };
        lenient().when(movementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        reservationService = new InventoryReservationService(
                itemRepository,
                reservationRepository,
                movementRepository,
                new InventoryProperties(900, 30000),
                txTemplate
        );
    }

    @Test
    void initializeProductStockRejectsUnapprovedSellerAndCreatesInitialMovement() {
        UUID productId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        assertThatThrownBy(() -> inventoryService.initializeProductStock(
                null, userId, productId, new UpsertInventoryRequest("SKU-1", 5)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(itemRepository.findByProductId(productId)).thenReturn(Optional.empty());
        when(itemRepository.existsBySkuIgnoreCase("SKU-1")).thenReturn(false);
        when(itemRepository.save(any(InventoryItemEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = inventoryService.initializeProductStock(
                sellerId, userId, productId, new UpsertInventoryRequest("sku-1", 10));

        assertThat(response.sku()).isEqualTo("SKU-1");
        assertThat(response.availableQty()).isEqualTo(10);
        assertThat(response.inStock()).isTrue();

        ArgumentCaptor<StockMovementEntity> movementCaptor = ArgumentCaptor.forClass(StockMovementEntity.class);
        verify(movementRepository).save(movementCaptor.capture());
        assertThat(movementCaptor.getValue().getMovementType()).isEqualTo(MovementType.INITIAL_STOCK);
        assertThat(movementCaptor.getValue().getQuantityDelta()).isEqualTo(10);
    }

    @Test
    void adjustSellerStockValidatesOwnershipZeroDeltaAndNegativeInsufficientStock() {
        UUID sellerId = UUID.randomUUID();
        UUID otherSellerId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        assertThatThrownBy(() -> inventoryService.adjustSellerStock(
                sellerId, userId, productId, new AdjustStockRequest(0, "noop")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        InventoryItemEntity otherItem = new InventoryItemEntity();
        otherItem.setProductId(productId);
        otherItem.setSellerId(otherSellerId);
        otherItem.setAvailableQty(5);
        when(itemRepository.findByProductId(productId)).thenReturn(Optional.of(otherItem));

        assertThatThrownBy(() -> inventoryService.adjustSellerStock(
                sellerId, userId, productId, new AdjustStockRequest(-2, "damaged")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        otherItem.setSellerId(sellerId);
        when(itemRepository.adjustAvailableAtomic(any(), any(Integer.class), any(Instant.class))).thenReturn(0);

        assertThatThrownBy(() -> inventoryService.adjustSellerStock(
                sellerId, userId, productId, new AdjustStockRequest(-10, "damaged")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void reservationLifecycleRejectsInvalidStateTransitionsAndMismatchedIdempotentReplay() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        when(reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId)).thenReturn(List.of());
        assertThatThrownBy(() -> reservationService.confirmOrderReservations(orderId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        InventoryReservationEntity released = new InventoryReservationEntity();
        released.setOrderId(orderId);
        released.setProductId(productId);
        released.setQuantity(2);
        released.setStatus(ReservationStatus.RELEASED);
        released.setExpiresAt(Instant.now().plusSeconds(300));

        when(reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId)).thenReturn(List.of(released));
        assertThatThrownBy(() -> reservationService.confirmOrderReservations(orderId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        // Mismatched quantity on same orderId must return 409
        assertThatThrownBy(() -> reservationService.reserveStock(
                new ReserveStockRequest(orderId, List.of(new ReservationLineRequest(productId, 5)))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        InventoryReservationEntity confirmed = new InventoryReservationEntity();
        confirmed.setOrderId(orderId);
        confirmed.setProductId(productId);
        confirmed.setQuantity(2);
        confirmed.setStatus(ReservationStatus.CONFIRMED);
        when(reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId)).thenReturn(List.of(confirmed));

        assertThatThrownBy(() -> reservationService.releaseOrderReservations(orderId, "cancel"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }
}

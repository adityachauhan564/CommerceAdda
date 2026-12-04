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
import com.commerceadda.inventory.web.dto.InventoryDtos.OrderReservationResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReservationItemResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReservationLineRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.ReserveStockRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class InventoryReservationService {

    private final InventoryItemRepository itemRepository;
    private final InventoryReservationRepository reservationRepository;
    private final StockMovementRepository movementRepository;
    private final InventoryProperties properties;
    private final TransactionTemplate transactionTemplate;

    public InventoryReservationService(
            InventoryItemRepository itemRepository,
            InventoryReservationRepository reservationRepository,
            StockMovementRepository movementRepository,
            InventoryProperties properties,
            TransactionTemplate transactionTemplate
    ) {
        this.itemRepository = itemRepository;
        this.reservationRepository = reservationRepository;
        this.movementRepository = movementRepository;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
    }

    public OrderReservationResponse reserveStock(ReserveStockRequest request) {
        Map<UUID, Integer> sortedQuantities = aggregateAndSortByProduct(request.items());

        try {
            return transactionTemplate.execute(status -> executeReserve(request.orderId(), sortedQuantities));
        } catch (DataIntegrityViolationException ex) {
            // Concurrent duplicate reservation attempt hit uk_inventory_reservations_order_product
            List<InventoryReservationEntity> existing =
                    reservationRepository.findAllByOrderIdOrderByProductIdAsc(request.orderId());
            if (!existing.isEmpty()) {
                verifyMatchingIdempotentRequest(existing, sortedQuantities);
                return toOrderResponse(request.orderId(), existing);
            }
            throw ex;
        }
    }

    @Transactional
    public OrderReservationResponse confirmOrderReservations(UUID orderId) {
        List<InventoryReservationEntity> reservations =
                reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId);
        if (reservations.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No reservations found for order " + orderId);
        }

        boolean allConfirmed = reservations.stream().allMatch(r -> r.getStatus() == ReservationStatus.CONFIRMED);
        if (allConfirmed) {
            return toOrderResponse(orderId, reservations);
        }

        Instant now = Instant.now();
        for (InventoryReservationEntity reservation : reservations) {
            if (reservation.getStatus() == ReservationStatus.RELEASED
                    || reservation.getStatus() == ReservationStatus.EXPIRED) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Cannot confirm reservation in terminal state " + reservation.getStatus());
            }
            if (reservation.getStatus() == ReservationStatus.RESERVED) {
                int transitioned = reservationRepository.transitionStatus(
                        reservation.getId(),
                        ReservationStatus.RESERVED,
                        ReservationStatus.CONFIRMED,
                        now
                );
                if (transitioned == 0) {
                    throw new ApiException(HttpStatus.CONFLICT,
                            "Reservation state changed concurrently for order " + orderId);
                }

                int confirmed = itemRepository.confirmAtomic(
                        reservation.getProductId(), reservation.getQuantity(), now);
                if (confirmed == 0) {
                    throw new IllegalStateException(
                            "Reserved quantity invariant violated for product " + reservation.getProductId());
                }

                InventoryItemEntity item = itemRepository.findByProductId(reservation.getProductId())
                        .orElseThrow(() -> new IllegalStateException("Inventory item missing"));
                recordMovement(item, orderId, MovementType.CONFIRM, 0, -reservation.getQuantity(),
                        "Order payment confirmed");
            }
        }

        return toOrderResponse(orderId, reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId));
    }

    @Transactional
    public OrderReservationResponse releaseOrderReservations(UUID orderId, String reason) {
        List<InventoryReservationEntity> reservations =
                reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId);
        if (reservations.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No reservations found for order " + orderId);
        }

        Instant now = Instant.now();
        String normalizedReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Order cancelled/compensated";

        for (InventoryReservationEntity reservation : reservations) {
            if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Cannot release an already confirmed reservation for order " + orderId);
            }
            if (reservation.getStatus() == ReservationStatus.RESERVED) {
                int transitioned = reservationRepository.transitionStatus(
                        reservation.getId(),
                        ReservationStatus.RESERVED,
                        ReservationStatus.RELEASED,
                        now
                );
                if (transitioned == 1) {
                    int released = itemRepository.releaseAtomic(
                            reservation.getProductId(), reservation.getQuantity(), now);
                    if (released == 0) {
                        throw new IllegalStateException(
                                "Reserved quantity invariant violated on release for product "
                                        + reservation.getProductId());
                    }
                    InventoryItemEntity item = itemRepository.findByProductId(reservation.getProductId())
                            .orElseThrow(() -> new IllegalStateException("Inventory item missing"));
                    recordMovement(item, orderId, MovementType.RELEASE,
                            reservation.getQuantity(), -reservation.getQuantity(), normalizedReason);
                }
            }
        }

        return toOrderResponse(orderId, reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId));
    }

    public int expireStaleReservations(Instant now) {
        List<InventoryReservationEntity> stale =
                reservationRepository.findByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(
                        ReservationStatus.RESERVED, now, PageRequest.of(0, 100));

        int expiredCount = 0;
        for (InventoryReservationEntity reservation : stale) {
            Boolean expired = transactionTemplate.execute(status -> expireSingle(reservation.getId(), now));
            if (Boolean.TRUE.equals(expired)) {
                expiredCount++;
            }
        }
        return expiredCount;
    }

    private boolean expireSingle(UUID reservationId, Instant now) {
        InventoryReservationEntity reservation = reservationRepository.findById(reservationId).orElse(null);
        if (reservation == null || reservation.getStatus() != ReservationStatus.RESERVED) {
            return false;
        }
        int transitioned = reservationRepository.transitionStatus(
                reservationId, ReservationStatus.RESERVED, ReservationStatus.EXPIRED, now);
        if (transitioned == 0) {
            return false;
        }
        int released = itemRepository.releaseAtomic(reservation.getProductId(), reservation.getQuantity(), now);
        if (released == 0) {
            throw new IllegalStateException(
                    "Reserved quantity invariant violated on expiry for product " + reservation.getProductId());
        }
        InventoryItemEntity item = itemRepository.findByProductId(reservation.getProductId())
                .orElseThrow(() -> new IllegalStateException("Inventory item missing"));
        recordMovement(item, reservation.getOrderId(), MovementType.EXPIRE,
                reservation.getQuantity(), -reservation.getQuantity(), "Reservation TTL expired");
        return true;
    }

    private OrderReservationResponse executeReserve(UUID orderId, Map<UUID, Integer> sortedQuantities) {
        List<InventoryReservationEntity> existing =
                reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId);
        if (!existing.isEmpty()) {
            verifyMatchingIdempotentRequest(existing, sortedQuantities);
            return toOrderResponse(orderId, existing);
        }

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.reservationTtlSeconds());

        for (Map.Entry<UUID, Integer> entry : sortedQuantities.entrySet()) {
            UUID productId = entry.getKey();
            int qty = entry.getValue();

            InventoryItemEntity item = itemRepository.findByProductId(productId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                            "Inventory record not found for product " + productId));
            UUID itemId = item.getId();

            int updated = itemRepository.reserveAtomic(productId, qty, now);
            if (updated == 0) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Insufficient stock for product " + productId);
            }

            InventoryReservationEntity reservation = new InventoryReservationEntity();
            reservation.setOrderId(orderId);
            reservation.setProductId(productId);
            reservation.setQuantity(qty);
            reservation.setStatus(ReservationStatus.RESERVED);
            reservation.setExpiresAt(expiresAt);
            reservationRepository.save(reservation);

            recordMovement(itemRepository.getReferenceById(itemId), orderId, MovementType.RESERVE,
                    -qty, qty, "Order checkout reservation");
        }

        return toOrderResponse(orderId, reservationRepository.findAllByOrderIdOrderByProductIdAsc(orderId));
    }

    private Map<UUID, Integer> aggregateAndSortByProduct(List<ReservationLineRequest> lines) {
        Map<UUID, Integer> sorted = new TreeMap<>();
        for (ReservationLineRequest line : lines) {
            sorted.merge(line.productId(), line.quantity(), Integer::sum);
        }
        return sorted;
    }

    private void verifyMatchingIdempotentRequest(
            List<InventoryReservationEntity> existing,
            Map<UUID, Integer> requested
    ) {
        if (existing.size() != requested.size()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Order reservation already exists with different items");
        }
        for (InventoryReservationEntity row : existing) {
            Integer expectedQty = requested.get(row.getProductId());
            if (expectedQty == null || expectedQty != row.getQuantity()) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Order reservation already exists with different quantities");
            }
        }
    }

    private void recordMovement(
            InventoryItemEntity item,
            UUID orderId,
            MovementType type,
            int quantityDelta,
            int reservedDelta,
            String reason
    ) {
        StockMovementEntity movement = new StockMovementEntity();
        movement.setInventoryItem(item);
        movement.setOrderId(orderId);
        movement.setMovementType(type);
        movement.setQuantityDelta(quantityDelta);
        movement.setReservedDelta(reservedDelta);
        movement.setReason(reason);
        movementRepository.save(movement);
    }

    private OrderReservationResponse toOrderResponse(UUID orderId, List<InventoryReservationEntity> rows) {
        List<ReservationItemResponse> items = rows.stream()
                .map(r -> new ReservationItemResponse(
                        r.getId(),
                        r.getOrderId(),
                        r.getProductId(),
                        r.getQuantity(),
                        r.getStatus(),
                        r.getExpiresAt()
                ))
                .toList();
        return new OrderReservationResponse(orderId, items);
    }
}

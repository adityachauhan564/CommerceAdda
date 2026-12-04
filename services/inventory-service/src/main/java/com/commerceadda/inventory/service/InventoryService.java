package com.commerceadda.inventory.service;

import com.commerceadda.inventory.domain.InventoryItemEntity;
import com.commerceadda.inventory.domain.MovementType;
import com.commerceadda.inventory.domain.StockMovementEntity;
import com.commerceadda.inventory.exception.ApiException;
import com.commerceadda.inventory.repository.InventoryItemRepository;
import com.commerceadda.inventory.repository.StockMovementRepository;
import com.commerceadda.inventory.web.dto.InventoryDtos.AdjustStockRequest;
import com.commerceadda.inventory.web.dto.InventoryDtos.InventoryAvailabilityResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.StockMovementResponse;
import com.commerceadda.inventory.web.dto.InventoryDtos.UpsertInventoryRequest;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final InventoryItemRepository itemRepository;
    private final StockMovementRepository movementRepository;

    public InventoryService(InventoryItemRepository itemRepository, StockMovementRepository movementRepository) {
        this.itemRepository = itemRepository;
        this.movementRepository = movementRepository;
    }

    @Transactional(readOnly = true)
    public InventoryAvailabilityResponse getAvailability(UUID productId) {
        InventoryItemEntity item = itemRepository.findByProductId(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Inventory record not found for product"));
        return toResponse(item);
    }

    @Transactional(readOnly = true)
    public List<InventoryAvailabilityResponse> getAvailabilityBatch(List<UUID> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return itemRepository.findAllByProductIdIn(productIds).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<InventoryAvailabilityResponse> listSellerInventory(UUID sellerId, Pageable pageable) {
        requireApprovedSellerId(sellerId);
        return itemRepository.findAllBySellerIdOrderBySkuAsc(sellerId, pageable)
                .map(this::toResponse);
    }

    @Transactional
    public InventoryAvailabilityResponse initializeProductStock(
            UUID sellerId,
            UUID userId,
            UUID productId,
            UpsertInventoryRequest request
    ) {
        requireApprovedSellerId(sellerId);
        String normalizedSku = request.sku().trim().toUpperCase(Locale.ROOT);

        var existingOpt = itemRepository.findByProductId(productId);
        if (existingOpt.isPresent()) {
            InventoryItemEntity existing = existingOpt.get();
            if (!existing.getSellerId().equals(sellerId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this inventory item");
            }
            throw new ApiException(HttpStatus.CONFLICT, "Inventory item already initialized for this product");
        }

        if (itemRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU already exists in inventory");
        }

        InventoryItemEntity item = new InventoryItemEntity();
        item.setProductId(productId);
        item.setSellerId(sellerId);
        item.setSku(normalizedSku);
        item.setAvailableQty(request.initialAvailableQty());
        item.setReservedQty(0);
        InventoryItemEntity saved = itemRepository.save(item);

        if (request.initialAvailableQty() > 0) {
            StockMovementEntity movement = new StockMovementEntity();
            movement.setInventoryItem(saved);
            movement.setMovementType(MovementType.INITIAL_STOCK);
            movement.setQuantityDelta(request.initialAvailableQty());
            movement.setReservedDelta(0);
            movement.setReason("Initial seller stock setup");
            movement.setCreatedBy(userId);
            movementRepository.save(movement);
        }

        return toResponse(saved);
    }

    @Transactional
    public InventoryAvailabilityResponse adjustSellerStock(
            UUID sellerId,
            UUID userId,
            UUID productId,
            AdjustStockRequest request
    ) {
        requireApprovedSellerId(sellerId);
        if (request.delta() == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Stock adjustment delta must be non-zero");
        }

        InventoryItemEntity item = findOwnedItem(sellerId, productId);
        int updated = itemRepository.adjustAvailableAtomic(productId, request.delta(), Instant.now());
        if (updated == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Insufficient available stock for negative adjustment");
        }

        InventoryItemEntity refreshed = itemRepository.findByProductId(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Inventory record not found"));

        StockMovementEntity movement = new StockMovementEntity();
        movement.setInventoryItem(refreshed);
        movement.setMovementType(MovementType.ADJUSTMENT);
        movement.setQuantityDelta(request.delta());
        movement.setReservedDelta(0);
        movement.setReason(request.reason().trim());
        movement.setCreatedBy(userId);
        movementRepository.save(movement);

        return toResponse(refreshed);
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponse> listSellerMovements(UUID sellerId, UUID productId, Pageable pageable) {
        requireApprovedSellerId(sellerId);
        InventoryItemEntity item = findOwnedItem(sellerId, productId);
        return movementRepository.findAllByInventoryItemIdOrderByCreatedAtDesc(item.getId(), pageable)
                .map(m -> new StockMovementResponse(
                        m.getId(),
                        m.getInventoryItem().getId(),
                        m.getOrderId(),
                        m.getMovementType(),
                        m.getQuantityDelta(),
                        m.getReservedDelta(),
                        m.getReason(),
                        m.getCreatedBy(),
                        m.getCreatedAt()
                ));
    }

    private InventoryItemEntity findOwnedItem(UUID sellerId, UUID productId) {
        InventoryItemEntity item = itemRepository.findByProductId(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Inventory record not found for product"));
        if (!item.getSellerId().equals(sellerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this inventory item");
        }
        return item;
    }

    private void requireApprovedSellerId(UUID sellerId) {
        if (sellerId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Approved seller profile is required");
        }
    }

    private InventoryAvailabilityResponse toResponse(InventoryItemEntity entity) {
        return new InventoryAvailabilityResponse(
                entity.getProductId(),
                entity.getSellerId(),
                entity.getSku(),
                entity.getAvailableQty(),
                entity.getReservedQty(),
                entity.getAvailableQty() > 0
        );
    }
}

package com.commerceadda.inventory.repository;

import com.commerceadda.inventory.domain.StockMovementEntity;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementRepository extends JpaRepository<StockMovementEntity, UUID> {
    Page<StockMovementEntity> findAllByInventoryItemIdOrderByCreatedAtDesc(UUID inventoryItemId, Pageable pageable);
}

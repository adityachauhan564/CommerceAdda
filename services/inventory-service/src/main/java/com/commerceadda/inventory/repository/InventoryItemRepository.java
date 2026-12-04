package com.commerceadda.inventory.repository;

import com.commerceadda.inventory.domain.InventoryItemEntity;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryItemRepository extends JpaRepository<InventoryItemEntity, UUID> {

    Optional<InventoryItemEntity> findByProductId(UUID productId);

    List<InventoryItemEntity> findAllByProductIdIn(Collection<UUID> productIds);

    Page<InventoryItemEntity> findAllBySellerIdOrderBySkuAsc(UUID sellerId, Pageable pageable);

    boolean existsBySkuIgnoreCase(String sku);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItemEntity i
               SET i.availableQty = i.availableQty - :qty,
                   i.reservedQty  = i.reservedQty + :qty,
                   i.version      = i.version + 1,
                   i.updatedAt    = :now
             WHERE i.productId = :productId
               AND i.availableQty >= :qty
            """)
    int reserveAtomic(@Param("productId") UUID productId, @Param("qty") int qty, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItemEntity i
               SET i.reservedQty = i.reservedQty - :qty,
                   i.version     = i.version + 1,
                   i.updatedAt   = :now
             WHERE i.productId = :productId
               AND i.reservedQty >= :qty
            """)
    int confirmAtomic(@Param("productId") UUID productId, @Param("qty") int qty, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItemEntity i
               SET i.availableQty = i.availableQty + :qty,
                   i.reservedQty  = i.reservedQty - :qty,
                   i.version      = i.version + 1,
                   i.updatedAt    = :now
             WHERE i.productId = :productId
               AND i.reservedQty >= :qty
            """)
    int releaseAtomic(@Param("productId") UUID productId, @Param("qty") int qty, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItemEntity i
               SET i.availableQty = i.availableQty + :delta,
                   i.version      = i.version + 1,
                   i.updatedAt    = :now
             WHERE i.productId = :productId
               AND (i.availableQty + :delta) >= 0
            """)
    int adjustAvailableAtomic(@Param("productId") UUID productId, @Param("delta") int delta, @Param("now") Instant now);
}

package com.commerceadda.inventory.repository;

import com.commerceadda.inventory.domain.InventoryReservationEntity;
import com.commerceadda.inventory.domain.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservationEntity, UUID> {

    List<InventoryReservationEntity> findAllByOrderIdOrderByProductIdAsc(UUID orderId);

    List<InventoryReservationEntity> findByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(
            ReservationStatus status,
            Instant cutoff,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryReservationEntity r
               SET r.status    = :newStatus,
                   r.updatedAt = :now
             WHERE r.id = :id
               AND r.status = :expectedStatus
            """)
    int transitionStatus(
            @Param("id") UUID id,
            @Param("expectedStatus") ReservationStatus expectedStatus,
            @Param("newStatus") ReservationStatus newStatus,
            @Param("now") Instant now
    );
}

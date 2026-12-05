package com.commerceadda.inventory.repository;

import com.commerceadda.inventory.domain.OutboxEventEntity;
import com.commerceadda.inventory.domain.OutboxStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity, UUID> {

    List<OutboxEventEntity> findAllByAggregateIdOrderByCreatedAtAsc(UUID aggregateId);

    long countByStatus(OutboxStatus status);

    @Query(value = """
            SELECT * FROM outbox_events
            WHERE status = 'PENDING'
              AND (next_attempt_at IS NULL OR next_attempt_at <= :now)
            ORDER BY created_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEventEntity> findPendingBatchForUpdate(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );
}

package com.commerceadda.order.repository;

import com.commerceadda.order.domain.SagaInstanceEntity;
import com.commerceadda.order.domain.SagaStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SagaInstanceRepository extends JpaRepository<SagaInstanceEntity, UUID> {

    Optional<SagaInstanceEntity> findByOrderId(UUID orderId);

    @Query("""
            SELECT s FROM SagaInstanceEntity s
            WHERE s.status = :status
              AND s.nextRetryAt IS NOT NULL
              AND s.nextRetryAt <= :now
              AND s.retryCount < :maxRetries
            ORDER BY s.nextRetryAt ASC
            """)
    List<SagaInstanceEntity> findDueRecoverySagas(
            @Param("status") SagaStatus status,
            @Param("now") Instant now,
            @Param("maxRetries") int maxRetries,
            Pageable pageable
    );
}

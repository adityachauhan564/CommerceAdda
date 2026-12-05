package com.commerceadda.payment.repository;

import com.commerceadda.payment.domain.PaymentEntity;
import com.commerceadda.payment.domain.PaymentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

    Optional<PaymentEntity> findByOrderId(UUID orderId);

    Optional<PaymentEntity> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentEntity> findByProviderReference(String providerReference);

    Page<PaymentEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<PaymentEntity> findByStatusOrderByCreatedAtDesc(PaymentStatus status, Pageable pageable);

    @Query("""
            SELECT p FROM PaymentEntity p
            WHERE p.status = :status
              AND p.nextReconciliationAt IS NOT NULL
              AND p.nextReconciliationAt <= :now
              AND p.reconciliationAttempts < :maxAttempts
            ORDER BY p.nextReconciliationAt ASC
            """)
    List<PaymentEntity> findDueForReconciliation(
            @Param("status") PaymentStatus status,
            @Param("now") Instant now,
            @Param("maxAttempts") int maxAttempts,
            Pageable pageable
    );
}

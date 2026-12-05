package com.commerceadda.payment.repository;

import com.commerceadda.payment.domain.PaymentAttemptEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttemptEntity, UUID> {

    List<PaymentAttemptEntity> findAllByPaymentIdOrderByCreatedAtAsc(UUID paymentId);

    int countByPaymentId(UUID paymentId);
}

package com.commerceadda.payment.repository;

import com.commerceadda.payment.domain.OutboxEventEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity, UUID> {

    List<OutboxEventEntity> findAllByAggregateIdOrderByCreatedAtAsc(UUID aggregateId);
}

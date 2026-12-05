package com.commerceadda.order.repository;

import com.commerceadda.order.domain.OrderStatusHistoryEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistoryEntity, UUID> {

    List<OrderStatusHistoryEntity> findAllByOrderIdOrderByCreatedAtAsc(UUID orderId);
}

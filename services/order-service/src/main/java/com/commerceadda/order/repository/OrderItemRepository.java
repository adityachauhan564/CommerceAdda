package com.commerceadda.order.repository;

import com.commerceadda.order.domain.OrderItemEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemRepository extends JpaRepository<OrderItemEntity, UUID> {

    List<OrderItemEntity> findAllByOrderIdOrderByCreatedAtAsc(UUID orderId);

    List<OrderItemEntity> findAllBySellerSubOrderIdOrderByCreatedAtAsc(UUID sellerSubOrderId);

    List<OrderItemEntity> findAllBySellerSubOrderIdInOrderByCreatedAtAsc(Collection<UUID> subOrderIds);
}

package com.commerceadda.order.repository;

import com.commerceadda.order.domain.SellerSubOrderEntity;
import com.commerceadda.order.domain.SubOrderStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SellerSubOrderRepository extends JpaRepository<SellerSubOrderEntity, UUID> {

    List<SellerSubOrderEntity> findAllByOrderIdOrderByCreatedAtAsc(UUID orderId);

    Page<SellerSubOrderEntity> findBySellerIdOrderByCreatedAtDesc(UUID sellerId, Pageable pageable);

    Page<SellerSubOrderEntity> findBySellerIdAndStatusOrderByCreatedAtDesc(UUID sellerId, SubOrderStatus status, Pageable pageable);

    Optional<SellerSubOrderEntity> findByIdAndSellerId(UUID id, UUID sellerId);
}

package com.commerceadda.identity.repository;

import com.commerceadda.identity.domain.SellerEntity;
import com.commerceadda.identity.domain.SellerStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SellerRepository extends JpaRepository<SellerEntity, UUID> {
    Optional<SellerEntity> findByUserId(UUID userId);
    boolean existsByUserId(UUID userId);
    boolean existsByStoreSlugIgnoreCase(String storeSlug);
    Page<SellerEntity> findByStatus(SellerStatus status, Pageable pageable);
}

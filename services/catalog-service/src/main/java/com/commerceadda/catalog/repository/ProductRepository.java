package com.commerceadda.catalog.repository;

import com.commerceadda.catalog.domain.ProductEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID>, JpaSpecificationExecutor<ProductEntity> {
    Optional<ProductEntity> findByIdAndActiveTrue(UUID id);
    Optional<ProductEntity> findBySlugIgnoreCaseAndActiveTrue(String slug);
    List<ProductEntity> findAllByIdInAndActiveTrue(Collection<UUID> ids);
    boolean existsBySkuIgnoreCase(String sku);
    boolean existsBySlugIgnoreCase(String slug);
}

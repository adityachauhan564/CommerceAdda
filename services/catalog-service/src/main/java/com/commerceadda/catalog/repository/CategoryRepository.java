package com.commerceadda.catalog.repository;

import com.commerceadda.catalog.domain.CategoryEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {
    Optional<CategoryEntity> findBySlugIgnoreCase(String slug);
    boolean existsBySlugIgnoreCase(String slug);
    List<CategoryEntity> findAllByActiveTrueOrderByNameAsc();
    List<CategoryEntity> findAllByOrderByNameAsc();
}

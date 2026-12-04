package com.commerceadda.catalog.service;

import com.commerceadda.catalog.domain.CategoryEntity;
import com.commerceadda.catalog.domain.ProductEntity;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    public static Specification<ProductEntity> filterProducts(
            Boolean activeOnly,
            UUID sellerId,
            String categorySlug,
            UUID categoryId,
            String brand,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String queryText
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (activeOnly != null) {
                predicates.add(cb.equal(root.get("active"), activeOnly));
            }
            if (sellerId != null) {
                predicates.add(cb.equal(root.get("sellerId"), sellerId));
            }
            if (brand != null && !brand.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("brand")), brand.trim().toLowerCase(Locale.ROOT)));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            if (categoryId != null) {
                Subquery<UUID> sq = query.subquery(UUID.class);
                Root<ProductEntity> subRoot = sq.correlate(root);
                Join<ProductEntity, CategoryEntity> catJoin = subRoot.join("categories");
                sq.select(subRoot.get("id")).where(cb.equal(catJoin.get("id"), categoryId));
                predicates.add(cb.exists(sq));
            }
            if (categorySlug != null && !categorySlug.isBlank()) {
                Subquery<UUID> sq = query.subquery(UUID.class);
                Root<ProductEntity> subRoot = sq.correlate(root);
                Join<ProductEntity, CategoryEntity> catJoin = subRoot.join("categories");
                sq.select(subRoot.get("id"))
                        .where(cb.equal(cb.lower(catJoin.get("slug")), categorySlug.trim().toLowerCase(Locale.ROOT)));
                predicates.add(cb.exists(sq));
            }
            if (queryText != null && !queryText.isBlank()) {
                String pattern = "%" + queryText.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(root.get("brand")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}

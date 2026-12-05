package com.commerceadda.catalog.service;

import com.commerceadda.catalog.domain.CategoryEntity;
import com.commerceadda.catalog.domain.ProductAttributeEntity;
import com.commerceadda.catalog.domain.ProductEntity;
import com.commerceadda.catalog.domain.ProductImageEntity;
import com.commerceadda.catalog.exception.ApiException;
import com.commerceadda.catalog.repository.CategoryRepository;
import com.commerceadda.catalog.repository.ProductRepository;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategorySummary;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductAttributeInput;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductAttributeResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductImageInput;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductImageResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductUpsertRequest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "price", "title", "updatedAt");

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> listPublicProducts(
            String queryText,
            String categorySlug,
            UUID categoryId,
            UUID sellerId,
            String brand,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Pageable pageable
    ) {
        validatePriceRange(minPrice, maxPrice);
        Pageable sanitized = sanitizePageable(pageable);
        return productRepository.findAll(
                ProductSpecifications.filterProducts(
                        Boolean.TRUE, sellerId, categorySlug, categoryId, brand, minPrice, maxPrice, queryText),
                sanitized
        ).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse getActiveProductById(UUID productId) {
        ProductEntity product = productRepository.findByIdAndActiveTrue(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "productBySlug", key = "#slug.trim().toLowerCase(T(java.util.Locale).ROOT)")
    public ProductResponse getActiveProductBySlug(String slug) {
        ProductEntity product = productRepository.findBySlugIgnoreCaseAndActiveTrue(slug.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getActiveProductsByIds(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return productRepository.findAllByIdInAndActiveTrue(ids).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> listSellerProducts(
            UUID sellerId,
            Boolean active,
            String queryText,
            Pageable pageable
    ) {
        requireApprovedSellerId(sellerId);
        Pageable sanitized = sanitizePageable(pageable);
        return productRepository.findAll(
                ProductSpecifications.filterProducts(active, sellerId, null, null, null, null, null, queryText),
                sanitized
        ).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse getSellerProduct(UUID sellerId, UUID productId) {
        ProductEntity product = findOwnedProduct(sellerId, productId);
        return toResponse(product);
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse createProduct(UUID sellerId, ProductUpsertRequest request) {
        requireApprovedSellerId(sellerId);

        String normalizedSku = request.sku().trim().toUpperCase(Locale.ROOT);
        String normalizedSlug = request.slug().trim().toLowerCase(Locale.ROOT);
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU already exists");
        }
        if (productRepository.existsBySlugIgnoreCase(normalizedSlug)) {
            throw new ApiException(HttpStatus.CONFLICT, "Product slug already exists");
        }

        ProductEntity product = new ProductEntity();
        product.setSellerId(sellerId);
        applyProductFields(product, request, normalizedSku, normalizedSlug);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse updateProduct(UUID sellerId, UUID productId, ProductUpsertRequest request) {
        ProductEntity product = findOwnedProduct(sellerId, productId);

        String normalizedSku = request.sku().trim().toUpperCase(Locale.ROOT);
        String normalizedSlug = request.slug().trim().toLowerCase(Locale.ROOT);
        if (!product.getSku().equalsIgnoreCase(normalizedSku)
                && productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU already exists");
        }
        if (!product.getSlug().equalsIgnoreCase(normalizedSlug)
                && productRepository.existsBySlugIgnoreCase(normalizedSlug)) {
            throw new ApiException(HttpStatus.CONFLICT, "Product slug already exists");
        }

        applyProductFields(product, request, normalizedSku, normalizedSlug);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse setSellerProductActive(UUID sellerId, UUID productId, boolean active) {
        ProductEntity product = findOwnedProduct(sellerId, productId);
        product.setActive(active);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse addSellerProductImage(UUID sellerId, UUID productId, ProductImageInput input) {
        ProductEntity product = findOwnedProduct(sellerId, productId);
        if (input.primary()) {
            product.getImages().forEach(img -> img.setPrimary(false));
        }
        ProductImageEntity img = new ProductImageEntity();
        img.setProduct(product);
        img.setUrl(input.url().trim());
        img.setAltText(input.altText() != null ? input.altText().trim() : null);
        img.setDisplayOrder(input.displayOrder());
        img.setPrimary(input.primary());
        product.getImages().add(img);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse deleteSellerProductImage(UUID sellerId, UUID productId, UUID imageId) {
        ProductEntity product = findOwnedProduct(sellerId, productId);
        boolean removed = product.getImages().removeIf(img -> imageId.equals(img.getId()));
        if (!removed) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Product image not found");
        }
        return toResponse(productRepository.save(product));
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse replaceSellerProductAttributes(
            UUID sellerId,
            UUID productId,
            List<ProductAttributeInput> attributes
    ) {
        ProductEntity product = findOwnedProduct(sellerId, productId);
        syncAttributes(product, attributes);
        return toResponse(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> listAllProductsForAdmin(
            Boolean active,
            UUID sellerId,
            String queryText,
            Pageable pageable
    ) {
        Pageable sanitized = sanitizePageable(pageable);
        return productRepository.findAll(
                ProductSpecifications.filterProducts(active, sellerId, null, null, null, null, null, queryText),
                sanitized
        ).map(this::toResponse);
    }

    @Transactional
    @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    public ProductResponse updateProductStatusByAdmin(UUID productId, boolean active) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));
        product.setActive(active);
        return toResponse(productRepository.save(product));
    }

    private ProductEntity findOwnedProduct(UUID sellerId, UUID productId) {
        requireApprovedSellerId(sellerId);
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!product.getSellerId().equals(sellerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this product");
        }
        return product;
    }

    private void requireApprovedSellerId(UUID sellerId) {
        if (sellerId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Approved seller profile is required");
        }
    }

    private void applyProductFields(
            ProductEntity product,
            ProductUpsertRequest request,
            String normalizedSku,
            String normalizedSlug
    ) {
        product.setSku(normalizedSku);
        product.setTitle(request.title().trim());
        product.setSlug(normalizedSlug);
        product.setDescription(request.description().trim());
        product.setPrice(request.price());
        product.setCurrency(request.currency() != null && !request.currency().isBlank()
                ? request.currency().trim().toUpperCase(Locale.ROOT)
                : "INR");
        product.setBrand(request.brand() != null && !request.brand().isBlank() ? request.brand().trim() : null);
        if (request.active() != null) {
            product.setActive(request.active());
        }

        if (request.categoryIds() != null) {
            Set<CategoryEntity> resolvedCategories = resolveCategories(request.categoryIds());
            product.getCategories().clear();
            product.getCategories().addAll(resolvedCategories);
        }

        if (request.images() != null) {
            product.getImages().clear();
            for (ProductImageInput input : request.images()) {
                ProductImageEntity img = new ProductImageEntity();
                img.setProduct(product);
                img.setUrl(input.url().trim());
                img.setAltText(input.altText() != null ? input.altText().trim() : null);
                img.setDisplayOrder(input.displayOrder());
                img.setPrimary(input.primary());
                product.getImages().add(img);
            }
        }

        if (request.attributes() != null) {
            syncAttributes(product, request.attributes());
        }
    }

    private void syncAttributes(ProductEntity product, List<ProductAttributeInput> inputs) {
        Map<String, String> desiredByKey = new LinkedHashMap<>();
        if (inputs != null) {
            for (ProductAttributeInput input : inputs) {
                desiredByKey.put(input.key().trim(), input.value().trim());
            }
        }

        Map<String, ProductAttributeEntity> existingByKey = new HashMap<>();
        for (ProductAttributeEntity attr : product.getAttributes()) {
            existingByKey.put(attr.getAttrKey(), attr);
        }

        product.getAttributes().removeIf(attr -> !desiredByKey.containsKey(attr.getAttrKey()));

        for (Map.Entry<String, String> entry : desiredByKey.entrySet()) {
            ProductAttributeEntity existing = existingByKey.get(entry.getKey());
            if (existing != null) {
                existing.setAttrValue(entry.getValue());
            } else {
                ProductAttributeEntity created = new ProductAttributeEntity();
                created.setProduct(product);
                created.setAttrKey(entry.getKey());
                created.setAttrValue(entry.getValue());
                product.getAttributes().add(created);
            }
        }
    }

    private Set<CategoryEntity> resolveCategories(Set<UUID> categoryIds) {
        if (categoryIds.isEmpty()) {
            return Set.of();
        }
        List<CategoryEntity> found = categoryRepository.findAllById(categoryIds);
        if (found.size() != categoryIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "One or more categoryIds do not exist");
        }
        return new HashSet<>(found);
    }

    private void validatePriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "minPrice cannot exceed maxPrice");
        }
    }

    private Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = pageable.getPageSize() <= 0 ? 20 : Math.min(pageable.getPageSize(), 100);
        List<Sort.Order> safeOrders = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            if (ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                safeOrders.add(order);
            } else {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported sort property: " + order.getProperty());
            }
        }
        Sort sort = safeOrders.isEmpty()
                ? Sort.by(Sort.Direction.DESC, "createdAt")
                : Sort.by(safeOrders);
        return PageRequest.of(page, size, sort);
    }

    private ProductResponse toResponse(ProductEntity entity) {
        List<CategorySummary> categories = entity.getCategories().stream()
                .sorted(Comparator.comparing(CategoryEntity::getName))
                .map(c -> new CategorySummary(c.getId(), c.getName(), c.getSlug()))
                .toList();

        List<ProductImageResponse> images = entity.getImages().stream()
                .sorted(Comparator.comparingInt(ProductImageEntity::getDisplayOrder)
                        .thenComparing(ProductImageEntity::getUrl))
                .map(img -> new ProductImageResponse(
                        img.getId(),
                        img.getUrl(),
                        img.getAltText(),
                        img.getDisplayOrder(),
                        img.isPrimary()
                ))
                .toList();

        List<ProductAttributeResponse> attributes = entity.getAttributes().stream()
                .sorted(Comparator.comparing(ProductAttributeEntity::getAttrKey))
                .map(attr -> new ProductAttributeResponse(
                        attr.getId(),
                        attr.getAttrKey(),
                        attr.getAttrValue()
                ))
                .toList();

        return new ProductResponse(
                entity.getId(),
                entity.getSellerId(),
                entity.getSku(),
                entity.getTitle(),
                entity.getSlug(),
                entity.getDescription(),
                entity.getPrice(),
                entity.getCurrency(),
                entity.getBrand(),
                entity.isActive(),
                categories,
                images,
                attributes,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}

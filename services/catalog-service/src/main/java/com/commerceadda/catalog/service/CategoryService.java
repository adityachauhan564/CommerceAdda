package com.commerceadda.catalog.service;

import com.commerceadda.catalog.domain.CategoryEntity;
import com.commerceadda.catalog.exception.ApiException;
import com.commerceadda.catalog.repository.CategoryRepository;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryRequest;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryResponse;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "categories", key = "'active'")
    public List<CategoryResponse> listActiveCategories() {
        return categoryRepository.findAllByActiveTrueOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "categoryBySlug", key = "#slug.trim().toLowerCase(T(java.util.Locale).ROOT)")
    public CategoryResponse getActiveBySlug(String slug) {
        CategoryEntity category = categoryRepository.findBySlugIgnoreCase(slug.trim())
                .filter(CategoryEntity::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
        return toResponse(category);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = "categories", allEntries = true),
            @CacheEvict(cacheNames = "categoryBySlug", allEntries = true),
            @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    })
    public CategoryResponse createCategory(CategoryRequest request) {
        String normalizedSlug = request.slug().trim().toLowerCase(Locale.ROOT);
        if (categoryRepository.existsBySlugIgnoreCase(normalizedSlug)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category slug already exists");
        }

        CategoryEntity entity = new CategoryEntity();
        applyFields(entity, request, normalizedSlug);
        return toResponse(categoryRepository.save(entity));
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = "categories", allEntries = true),
            @CacheEvict(cacheNames = "categoryBySlug", allEntries = true),
            @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    })
    public CategoryResponse updateCategory(UUID categoryId, CategoryRequest request) {
        CategoryEntity entity = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));

        String normalizedSlug = request.slug().trim().toLowerCase(Locale.ROOT);
        if (!entity.getSlug().equalsIgnoreCase(normalizedSlug)
                && categoryRepository.existsBySlugIgnoreCase(normalizedSlug)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category slug already exists");
        }
        if (request.parentId() != null && request.parentId().equals(categoryId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Category cannot be its own parent");
        }

        applyFields(entity, request, normalizedSlug);
        return toResponse(categoryRepository.save(entity));
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = "categories", allEntries = true),
            @CacheEvict(cacheNames = "categoryBySlug", allEntries = true),
            @CacheEvict(cacheNames = "productBySlug", allEntries = true)
    })
    public void deleteCategory(UUID categoryId) {
        CategoryEntity entity = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
        categoryRepository.delete(entity);
    }

    private void applyFields(CategoryEntity entity, CategoryRequest request, String normalizedSlug) {
        entity.setName(request.name().trim());
        entity.setSlug(normalizedSlug);
        entity.setDescription(request.description() != null ? request.description().trim() : null);
        entity.setActive(request.active() == null || request.active());

        if (request.parentId() != null) {
            CategoryEntity parent = categoryRepository.findById(request.parentId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Parent category not found"));
            entity.setParent(parent);
        } else {
            entity.setParent(null);
        }
    }

    private CategoryResponse toResponse(CategoryEntity entity) {
        return new CategoryResponse(
                entity.getId(),
                entity.getName(),
                entity.getSlug(),
                entity.getDescription(),
                entity.getParent() != null ? entity.getParent().getId() : null,
                entity.isActive(),
                entity.getCreatedAt()
        );
    }
}

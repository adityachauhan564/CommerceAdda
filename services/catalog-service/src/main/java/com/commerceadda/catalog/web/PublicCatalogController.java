package com.commerceadda.catalog.web;

import com.commerceadda.catalog.service.CategoryService;
import com.commerceadda.catalog.service.ProductService;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PublicCatalogController {

    private final ProductService productService;
    private final CategoryService categoryService;

    public PublicCatalogController(ProductService productService, CategoryService categoryService) {
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @GetMapping("/products")
    public ResponseEntity<Page<ProductResponse>> listProducts(
            @RequestParam(name = "q", required = false) String queryText,
            @RequestParam(name = "category", required = false) String categorySlug,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID sellerId,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(productService.listPublicProducts(
                queryText, categorySlug, categoryId, sellerId, brand, minPrice, maxPrice, pageable
        ));
    }

    @GetMapping("/products/batch")
    public ResponseEntity<List<ProductResponse>> getProductsBatch(@RequestParam List<UUID> ids) {
        return ResponseEntity.ok(productService.getActiveProductsByIds(ids));
    }

    @GetMapping("/products/slug/{slug}")
    public ResponseEntity<ProductResponse> getProductBySlug(@PathVariable String slug) {
        return ResponseEntity.ok(productService.getActiveProductBySlug(slug));
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<ProductResponse> getProductById(@PathVariable UUID productId) {
        return ResponseEntity.ok(productService.getActiveProductById(productId));
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryResponse>> listCategories() {
        return ResponseEntity.ok(categoryService.listActiveCategories());
    }

    @GetMapping("/categories/{slug}")
    public ResponseEntity<CategoryResponse> getCategoryBySlug(@PathVariable String slug) {
        return ResponseEntity.ok(categoryService.getActiveBySlug(slug));
    }
}

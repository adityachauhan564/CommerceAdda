package com.commerceadda.catalog.web;

import com.commerceadda.catalog.service.CategoryService;
import com.commerceadda.catalog.service.ProductService;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryRequest;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductStatusRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS')")
public class AdminCatalogController {

    private final ProductService productService;
    private final CategoryService categoryService;

    public AdminCatalogController(ProductService productService, CategoryService categoryService) {
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @GetMapping("/admin/products")
    public ResponseEntity<Page<ProductResponse>> listAllProducts(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) UUID sellerId,
            @RequestParam(name = "q", required = false) String queryText,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(productService.listAllProductsForAdmin(active, sellerId, queryText, pageable));
    }

    @PatchMapping("/admin/products/{productId}/status")
    public ResponseEntity<ProductResponse> updateProductStatus(
            @PathVariable UUID productId,
            @Valid @RequestBody ProductStatusRequest request
    ) {
        return ResponseEntity.ok(productService.updateProductStatusByAdmin(productId, request.active()));
    }

    @GetMapping("/admin/categories")
    public ResponseEntity<List<CategoryResponse>> listAllCategories() {
        return ResponseEntity.ok(categoryService.listAllCategories());
    }

    @PostMapping("/categories")
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoryService.createCategory(request));
    }

    @PutMapping("/categories/{categoryId}")
    public ResponseEntity<CategoryResponse> updateCategory(
            @PathVariable UUID categoryId,
            @Valid @RequestBody CategoryRequest request
    ) {
        return ResponseEntity.ok(categoryService.updateCategory(categoryId, request));
    }

    @DeleteMapping("/categories/{categoryId}")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID categoryId) {
        categoryService.deleteCategory(categoryId);
        return ResponseEntity.noContent().build();
    }
}

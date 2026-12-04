package com.commerceadda.catalog.web;

import com.commerceadda.catalog.security.AuthenticatedUser;
import com.commerceadda.catalog.service.ProductService;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductAttributeInput;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductImageInput;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductUpsertRequest;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/v1/seller/products")
@PreAuthorize("hasRole('SELLER')")
public class SellerProductController {

    private final ProductService productService;

    public SellerProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public ResponseEntity<Page<ProductResponse>> listMyProducts(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) Boolean active,
            @RequestParam(name = "q", required = false) String queryText,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(productService.listSellerProducts(user.sellerId(), active, queryText, pageable));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponse> getMyProduct(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId
    ) {
        return ResponseEntity.ok(productService.getSellerProduct(user.sellerId(), productId));
    }

    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ProductUpsertRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createProduct(user.sellerId(), request));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<ProductResponse> updateProduct(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @Valid @RequestBody ProductUpsertRequest request
    ) {
        return ResponseEntity.ok(productService.updateProduct(user.sellerId(), productId, request));
    }

    @PatchMapping("/{productId}/activate")
    public ResponseEntity<ProductResponse> activateProduct(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId
    ) {
        return ResponseEntity.ok(productService.setSellerProductActive(user.sellerId(), productId, true));
    }

    @PatchMapping("/{productId}/deactivate")
    public ResponseEntity<ProductResponse> deactivateProduct(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId
    ) {
        return ResponseEntity.ok(productService.setSellerProductActive(user.sellerId(), productId, false));
    }

    @PostMapping("/{productId}/images")
    public ResponseEntity<ProductResponse> addProductImage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @Valid @RequestBody ProductImageInput imageInput
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.addSellerProductImage(user.sellerId(), productId, imageInput));
    }

    @DeleteMapping("/{productId}/images/{imageId}")
    public ResponseEntity<ProductResponse> deleteProductImage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @PathVariable UUID imageId
    ) {
        return ResponseEntity.ok(productService.deleteSellerProductImage(user.sellerId(), productId, imageId));
    }

    @PutMapping("/{productId}/attributes")
    public ResponseEntity<ProductResponse> replaceProductAttributes(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID productId,
            @Valid @RequestBody List<ProductAttributeInput> attributes
    ) {
        return ResponseEntity.ok(productService.replaceSellerProductAttributes(user.sellerId(), productId, attributes));
    }
}

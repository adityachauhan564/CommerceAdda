package com.commerceadda.catalog.service;

import com.commerceadda.catalog.domain.CategoryEntity;
import com.commerceadda.catalog.domain.ProductEntity;
import com.commerceadda.catalog.exception.ApiException;
import com.commerceadda.catalog.repository.CategoryRepository;
import com.commerceadda.catalog.repository.ProductRepository;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryRequest;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductUpsertRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductAndCategoryServiceTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryRepository categoryRepository;

    private ProductService productService;
    private CategoryService categoryService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository, categoryRepository);
        categoryService = new CategoryService(categoryRepository);
    }

    @Test
    void createProductRequiresSellerIdAndRejectsDuplicateSku() {
        var req = new ProductUpsertRequest(
                "CA-TEST-1",
                "Test Product",
                "test-product",
                "Description",
                new BigDecimal("999.00"),
                "INR",
                "Brand",
                true,
                Set.of(),
                List.of(),
                List.of()
        );

        assertThatThrownBy(() -> productService.createProduct(null, req))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);

        UUID sellerId = UUID.randomUUID();
        when(productRepository.existsBySkuIgnoreCase("CA-TEST-1")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(sellerId, req))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void sellerCannotMutateAnotherSellersProduct() {
        UUID ownerSellerId = UUID.randomUUID();
        UUID intruderSellerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        ProductEntity product = new ProductEntity();
        product.setId(productId);
        product.setSellerId(ownerSellerId);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> productService.setSellerProductActive(intruderSellerId, productId, false))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void publicListRejectsInvalidPriceRangeOrSortProperty() {
        assertThatThrownBy(() -> productService.listPublicProducts(
                null, null, null, null, null,
                new BigDecimal("500.00"), new BigDecimal("100.00"),
                PageRequest.of(0, 10)))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> productService.listPublicProducts(
                null, null, null, null, null, null, null,
                PageRequest.of(0, 10, Sort.by("unknownField"))))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void categoryRejectsDuplicateSlugAndSelfParent() {
        when(categoryRepository.existsBySlugIgnoreCase("electronics")).thenReturn(true);
        assertThatThrownBy(() -> categoryService.createCategory(
                new CategoryRequest("Electronics", "electronics", null, null, true)))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        UUID id = UUID.randomUUID();
        CategoryEntity existing = new CategoryEntity();
        existing.setId(id);
        existing.setSlug("books");
        when(categoryRepository.findById(id)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> categoryService.updateCategory(
                id, new CategoryRequest("Books", "books", null, id, true)))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}

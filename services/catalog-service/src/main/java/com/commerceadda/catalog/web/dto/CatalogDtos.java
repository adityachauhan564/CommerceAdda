package com.commerceadda.catalog.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Pattern(regexp = "^[a-z0-9-]+$", message = "slug must contain lowercase letters, numbers, and hyphens")
            @Size(min = 2, max = 140) String slug,
            @Size(max = 500) String description,
            UUID parentId,
            Boolean active
    ) {
    }

    public record CategoryResponse(
            UUID id,
            String name,
            String slug,
            String description,
            UUID parentId,
            boolean active,
            Instant createdAt
    ) {
    }

    public record CategorySummary(
            UUID id,
            String name,
            String slug
    ) {
    }

    public record ProductImageInput(
            @NotBlank @Size(max = 512) String url,
            @Size(max = 255) String altText,
            @Min(0) int displayOrder,
            boolean primary
    ) {
    }

    public record ProductImageResponse(
            UUID id,
            String url,
            String altText,
            int displayOrder,
            boolean primary
    ) {
    }

    public record ProductAttributeInput(
            @NotBlank @Size(max = 100) String key,
            @NotBlank @Size(max = 255) String value
    ) {
    }

    public record ProductAttributeResponse(
            UUID id,
            String key,
            String value
    ) {
    }

    public record ProductUpsertRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "sku may contain letters, numbers, underscores, and hyphens")
            @Size(min = 2, max = 64) String sku,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Pattern(regexp = "^[a-z0-9-]+$", message = "slug must contain lowercase letters, numbers, and hyphens")
            @Size(min = 3, max = 220) String slug,
            @NotBlank @Size(max = 10000) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code") String currency,
            @Size(max = 120) String brand,
            Boolean active,
            Set<UUID> categoryIds,
            @Valid List<ProductImageInput> images,
            @Valid List<ProductAttributeInput> attributes
    ) {
    }

    public record ProductStatusRequest(
            @NotNull Boolean active
    ) {
    }

    public record ProductResponse(
            UUID id,
            UUID sellerId,
            String sku,
            String title,
            String slug,
            String description,
            BigDecimal price,
            String currency,
            String brand,
            boolean active,
            List<CategorySummary> categories,
            List<ProductImageResponse> images,
            List<ProductAttributeResponse> attributes,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}

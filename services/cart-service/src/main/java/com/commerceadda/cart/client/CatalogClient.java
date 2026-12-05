package com.commerceadda.cart.client;

import com.commerceadda.cart.exception.ApiException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class CatalogClient {

    private static final String CB_INSTANCE = "catalogService";
    private static final ParameterizedTypeReference<List<ProductSnapshot>> PRODUCT_LIST_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient catalogRestClient;
    private final ResilientClientExecutor resilientExecutor;

    @Autowired
    public CatalogClient(
            @Qualifier("catalogRestClient") RestClient catalogRestClient,
            ResilientClientExecutor resilientExecutor
    ) {
        this.catalogRestClient = catalogRestClient;
        this.resilientExecutor = resilientExecutor;
    }

    public CatalogClient(RestClient catalogRestClient) {
        this(catalogRestClient, new ResilientClientExecutor());
    }

    public ProductSnapshot getActiveProduct(UUID productId) {
        try {
            ProductSnapshot product = resilientExecutor.executeRead(CB_INSTANCE, () ->
                    catalogRestClient.get()
                            .uri("/api/v1/products/{productId}", productId)
                            .retrieve()
                            .body(ProductSnapshot.class));
            if (product == null || !product.active()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Active product not found: " + productId);
            }
            return product;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Active product not found: " + productId);
        } catch (CallNotPermittedException | RestClientResponseException | ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Catalog service is currently unavailable");
        }
    }

    public Map<UUID, ProductSnapshot> getActiveProductsBatch(Collection<UUID> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        String idsParam = productIds.stream().distinct().map(UUID::toString).collect(Collectors.joining(","));
        try {
            List<ProductSnapshot> products = resilientExecutor.executeRead(CB_INSTANCE, () ->
                    catalogRestClient.get()
                            .uri(uriBuilder -> uriBuilder.path("/api/v1/products/batch").queryParam("ids", idsParam).build())
                            .retrieve()
                            .body(PRODUCT_LIST_TYPE));
            if (products == null) {
                return Map.of();
            }
            Map<UUID, ProductSnapshot> result = new LinkedHashMap<>();
            for (ProductSnapshot product : products) {
                if (product.active()) {
                    result.put(product.id(), product);
                }
            }
            return result;
        } catch (CallNotPermittedException | RestClientResponseException | ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Catalog service is currently unavailable");
        }
    }

    public record ProductImageSummary(
            UUID id,
            String url,
            String altText,
            int displayOrder,
            boolean primary
    ) {
    }

    public record ProductSnapshot(
            UUID id,
            UUID sellerId,
            String sku,
            String title,
            String slug,
            BigDecimal price,
            String currency,
            boolean active,
            List<ProductImageSummary> images
    ) {
        public String primaryImageUrl() {
            if (images == null || images.isEmpty()) {
                return null;
            }
            return images.stream()
                    .filter(ProductImageSummary::primary)
                    .map(ProductImageSummary::url)
                    .findFirst()
                    .orElse(images.getFirst().url());
        }
    }
}

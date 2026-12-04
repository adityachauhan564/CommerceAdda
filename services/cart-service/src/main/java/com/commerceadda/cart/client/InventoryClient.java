package com.commerceadda.cart.client;

import com.commerceadda.cart.exception.ApiException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class InventoryClient {

    private static final ParameterizedTypeReference<List<InventorySnapshot>> AVAILABILITY_LIST_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient inventoryRestClient;

    public InventoryClient(@Qualifier("inventoryRestClient") RestClient inventoryRestClient) {
        this.inventoryRestClient = inventoryRestClient;
    }

    public InventorySnapshot getAvailability(UUID productId) {
        try {
            InventorySnapshot snapshot = inventoryRestClient.get()
                    .uri("/api/v1/inventory/products/{productId}", productId)
                    .retrieve()
                    .body(InventorySnapshot.class);
            if (snapshot == null) {
                return new InventorySnapshot(productId, null, null, 0, 0, false);
            }
            return snapshot;
        } catch (HttpClientErrorException.NotFound ex) {
            return new InventorySnapshot(productId, null, null, 0, 0, false);
        } catch (RestClientResponseException | ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service is currently unavailable");
        }
    }

    public Map<UUID, InventorySnapshot> getAvailabilityBatch(Collection<UUID> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        String idsParam = productIds.stream().distinct().map(UUID::toString).collect(Collectors.joining(","));
        try {
            List<InventorySnapshot> items = inventoryRestClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/inventory/availability")
                            .queryParam("productIds", idsParam)
                            .build())
                    .retrieve()
                    .body(AVAILABILITY_LIST_TYPE);
            if (items == null) {
                return Map.of();
            }
            Map<UUID, InventorySnapshot> result = new LinkedHashMap<>();
            for (InventorySnapshot item : items) {
                result.put(item.productId(), item);
            }
            return result;
        } catch (RestClientResponseException | ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service is currently unavailable");
        }
    }

    public record InventorySnapshot(
            UUID productId,
            UUID sellerId,
            String sku,
            int availableQty,
            int reservedQty,
            boolean inStock
    ) {
    }
}

package com.commerceadda.order.client;

import com.commerceadda.order.exception.ApiException;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class CartClient {

    private static final Logger log = LoggerFactory.getLogger(CartClient.class);

    private final RestClient cartRestClient;

    public CartClient(@Qualifier("cartRestClient") RestClient cartRestClient) {
        this.cartRestClient = cartRestClient;
    }

    public CartSnapshot getCustomerCart(String authorizationHeader) {
        try {
            CartSnapshot cart = cartRestClient.get()
                    .uri("/api/v1/cart")
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .body(CartSnapshot.class);
            if (cart == null) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Cart service returned an empty response");
            }
            return cart;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Cart service is currently unavailable");
        }
    }

    public void clearCustomerCartBestEffort(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return;
        }
        try {
            cartRestClient.delete()
                    .uri("/api/v1/cart")
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ex) {
            log.warn("Best-effort cart clear failed after order confirmation: {}", ex.getMessage());
        }
    }

    public record CartItemSnapshot(
            UUID productId,
            int quantity
    ) {
    }

    public record CartSnapshot(
            UUID cartId,
            UUID userId,
            List<CartItemSnapshot> items
    ) {
    }
}

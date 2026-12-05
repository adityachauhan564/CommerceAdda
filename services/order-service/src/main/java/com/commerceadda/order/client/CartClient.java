package com.commerceadda.order.client;

import com.commerceadda.order.exception.ApiException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class CartClient {

    private static final String CB_INSTANCE = "cartService";
    private static final Logger log = LoggerFactory.getLogger(CartClient.class);

    private final RestClient cartRestClient;
    private final ResilientClientExecutor resilientExecutor;

    @Autowired
    public CartClient(
            @Qualifier("cartRestClient") RestClient cartRestClient,
            ResilientClientExecutor resilientExecutor
    ) {
        this.cartRestClient = cartRestClient;
        this.resilientExecutor = resilientExecutor;
    }

    public CartClient(RestClient cartRestClient) {
        this(cartRestClient, new ResilientClientExecutor());
    }

    public CartSnapshot getCustomerCart(String authorizationHeader) {
        try {
            CartSnapshot cart = resilientExecutor.executeRead(CB_INSTANCE, () ->
                    cartRestClient.get()
                            .uri("/api/v1/cart")
                            .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                            .retrieve()
                            .body(CartSnapshot.class));
            if (cart == null) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Cart service returned an empty response");
            }
            return cart;
        } catch (CallNotPermittedException | RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Cart service is currently unavailable");
        }
    }

    public void clearCustomerCartBestEffort(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return;
        }
        try {
            resilientExecutor.executeCircuitBroken(CB_INSTANCE, () ->
                    cartRestClient.delete()
                            .uri("/api/v1/cart")
                            .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                            .retrieve()
                            .toBodilessEntity());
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

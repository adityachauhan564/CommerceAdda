package com.commerceadda.cart.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.commerceadda.cart.exception.ApiException;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class CartClientResilienceTest {

    private HttpServer server;
    private int port;
    private final AtomicInteger inventoryCalls = new AtomicInteger(0);

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        port = server.getAddress().getPort();
        server.createContext("/api/v1/inventory/products/", exchange -> {
            inventoryCalls.incrementAndGet();
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void opensInventoryCircuitBreakerAndFailsFastWith503() {
        CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .build());
        RetryRegistry retryRegistry = RetryRegistry.of(RetryConfig.custom().maxAttempts(1).build());

        InventoryClient client = new InventoryClient(
                RestClient.builder().baseUrl("http://localhost:" + port).build(),
                new ResilientClientExecutor(cbRegistry, retryRegistry)
        );

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> client.getAvailability(UUID.randomUUID()))
                    .isInstanceOf(ApiException.class);
        }

        assertThat(cbRegistry.circuitBreaker("inventoryService").getState()).isEqualTo(CircuitBreaker.State.OPEN);
        int callsBeforeShortCircuit = inventoryCalls.get();

        assertThatThrownBy(() -> client.getAvailability(UUID.randomUUID()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("unavailable");
        assertThat(inventoryCalls.get()).isEqualTo(callsBeforeShortCircuit);
    }
}

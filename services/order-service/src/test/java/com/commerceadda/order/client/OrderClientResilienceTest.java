package com.commerceadda.order.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.commerceadda.order.exception.ApiException;
import com.commerceadda.order.security.JwtProperties;
import com.commerceadda.order.security.JwtService;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

class OrderClientResilienceTest {

    private HttpServer server;
    private int port;
    private final AtomicInteger catalogCalls = new AtomicInteger(0);
    private final AtomicInteger paymentCalls = new AtomicInteger(0);
    private volatile boolean catalogRecoverAfterTwo = false;
    private volatile int paymentStatusCode = 503;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        port = server.getAddress().getPort();
        server.createContext("/api/v1/products/batch", exchange -> {
            int attempt = catalogCalls.incrementAndGet();
            if (catalogRecoverAfterTwo && attempt >= 3) {
                String payload = """
                        [{"id":"33333333-3333-3333-3333-333333333001","sellerId":"11111111-1111-1111-1111-111111111001","sku":"SKU-1","title":"Verified Item","slug":"verified-item","price":1000.00,"currency":"INR","active":true,"images":[]}]
                        """;
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
                return;
            }
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.createContext("/api/v1/payments/intents", exchange -> {
            paymentCalls.incrementAndGet();
            exchange.sendResponseHeaders(paymentStatusCode, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void retriesTransientReadFailureBeforeRecovering() {
        catalogRecoverAfterTwo = true;
        CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(10)
                .build());
        RetryRegistry retryRegistry = RetryRegistry.of(RetryConfig.custom()
                .maxAttempts(3)
                .waitDuration(Duration.ofMillis(10))
                .retryExceptions(RestClientResponseException.class)
                .build());

        CatalogClient client = new CatalogClient(
                RestClient.builder().baseUrl("http://localhost:" + port).build(),
                new ResilientClientExecutor(cbRegistry, retryRegistry)
        );

        UUID id = UUID.fromString("33333333-3333-3333-3333-333333333001");
        var products = client.getActiveProductsBatch(List.of(id));

        assertThat(products).containsKey(id);
        assertThat(catalogCalls.get()).isEqualTo(3);
    }

    @Test
    void opensCircuitBreakerAfterRepeatedPayment5xxAndDegradesSafelyToUnknown() {
        paymentStatusCode = 503;
        CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .build());
        RetryRegistry retryRegistry = RetryRegistry.ofDefaults();

        JwtService jwtService = new JwtService(new JwtProperties("change_me_local_dev_secret_key_at_least_32_bytes_long"));
        PaymentClient client = new PaymentClient(
                RestClient.builder().baseUrl("http://localhost:" + port).build(),
                jwtService,
                new ResilientClientExecutor(cbRegistry, retryRegistry)
        );

        for (int i = 0; i < 4; i++) {
            var res = client.processPayment(new PaymentClient.PaymentIntentRequest(
                    UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("499.00"), "INR", "CARD", null));
            assertThat(res.status()).isEqualTo(PaymentClient.PaymentOutcomeStatus.UNKNOWN);
        }

        CircuitBreaker breaker = cbRegistry.circuitBreaker("paymentService");
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        int callsWhenOpened = paymentCalls.get();

        // Subsequent call must short-circuit without invoking downstream payment HTTP stub
        var fastFailResult = client.processPayment(new PaymentClient.PaymentIntentRequest(
                UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("499.00"), "INR", "CARD", null));
        assertThat(fastFailResult.status()).isEqualTo(PaymentClient.PaymentOutcomeStatus.UNKNOWN);
        assertThat(paymentCalls.get()).isEqualTo(callsWhenOpened);
    }

    @Test
    void opensCatalogCircuitBreakerAndThrows503FastFailWhenOpen() {
        CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .build());
        RetryRegistry retryRegistry = RetryRegistry.of(RetryConfig.custom().maxAttempts(1).build());

        CatalogClient client = new CatalogClient(
                RestClient.builder().baseUrl("http://localhost:" + port).build(),
                new ResilientClientExecutor(cbRegistry, retryRegistry)
        );

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> client.getActiveProductsBatch(List.of(UUID.randomUUID())))
                    .isInstanceOf(ApiException.class);
        }

        assertThat(cbRegistry.circuitBreaker("catalogService").getState()).isEqualTo(CircuitBreaker.State.OPEN);
        int callsWhenOpened = catalogCalls.get();

        assertThatThrownBy(() -> client.getActiveProductsBatch(List.of(UUID.randomUUID())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("unavailable");
        assertThat(catalogCalls.get()).isEqualTo(callsWhenOpened);
    }
}

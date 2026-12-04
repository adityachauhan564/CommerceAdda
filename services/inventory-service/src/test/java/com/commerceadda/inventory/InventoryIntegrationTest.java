package com.commerceadda.inventory;

import com.commerceadda.inventory.domain.ReservationStatus;
import com.commerceadda.inventory.service.InventoryReservationService;
import com.commerceadda.inventory.web.CorrelationIdFilter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class InventoryIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";
    private static final UUID SEEDED_PRODUCT_1 = UUID.fromString("33333333-3333-3333-3333-333333333001");
    private static final UUID SEEDED_PRODUCT_2 = UUID.fromString("33333333-3333-3333-3333-333333333002");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryReservationService reservationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void publicAvailabilityEndpointsWorkWithoutAuthAndReturnSeededData() throws Exception {
        HttpResponse<String> single = send("GET", "/api/v1/inventory/products/" + SEEDED_PRODUCT_1, null, null);
        assertThat(single.statusCode()).isEqualTo(200);
        assertThat(single.headers().firstValue(CorrelationIdFilter.CORRELATION_ID_HEADER)).isPresent();
        JsonNode node = objectMapper.readTree(single.body());
        assertThat(node.get("sku").asText()).isEqualTo("CA-AUDIO-001");
        assertThat(node.get("availableQty").asInt()).isEqualTo(25);
        assertThat(node.get("inStock").asBoolean()).isTrue();

        HttpResponse<String> batch = send(
                "GET",
                "/api/v1/inventory/availability?productIds=" + SEEDED_PRODUCT_1 + "," + SEEDED_PRODUCT_2,
                null,
                null
        );
        assertThat(batch.statusCode()).isEqualTo(200);
        JsonNode batchJson = objectMapper.readTree(batch.body());
        assertThat(batchJson.isArray()).isTrue();
        assertThat(batchJson).hasSize(2);

        HttpResponse<String> missing = send("GET", "/api/v1/inventory/products/" + UUID.randomUUID(), null, null);
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(objectMapper.readTree(missing.body()).get("correlationId").asText()).isNotBlank();
    }

    @Test
    void sellerStockManagementAndOwnershipRbacAreEnforced() throws Exception {
        UUID sellerA = UUID.randomUUID();
        UUID sellerB = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        String sellerAToken = signToken(UUID.randomUUID(), "sellerA@commerceadda.dev", List.of("SELLER"), sellerA);
        String sellerBToken = signToken(UUID.randomUUID(), "sellerB@commerceadda.dev", List.of("SELLER"), sellerB);
        String customerToken = signToken(UUID.randomUUID(), "cust@commerceadda.dev", List.of("CUSTOMER"), null);

        // CUSTOMER cannot call seller inventory endpoint
        HttpResponse<String> forbidden = send("PUT", "/api/v1/seller/inventory/" + productId, customerToken,
                """
                {"sku":"TEST-SELL-01","initialAvailableQty":10}
                """);
        assertThat(forbidden.statusCode()).isEqualTo(403);

        // Seller A initializes inventory
        HttpResponse<String> created = send("PUT", "/api/v1/seller/inventory/" + productId, sellerAToken,
                """
                {"sku":"TEST-SELL-01","initialAvailableQty":10}
                """);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(objectMapper.readTree(created.body()).get("availableQty").asInt()).isEqualTo(10);

        // Seller B cannot adjust Seller A's inventory
        HttpResponse<String> idor = send("PATCH", "/api/v1/seller/inventory/" + productId + "/stock", sellerBToken,
                """
                {"delta":-2,"reason":"Unauthorized attempt"}
                """);
        assertThat(idor.statusCode()).isEqualTo(403);

        // Seller A adjusts stock down cleanly, then cannot make stock negative
        HttpResponse<String> adjusted = send("PATCH", "/api/v1/seller/inventory/" + productId + "/stock", sellerAToken,
                """
                {"delta":-4,"reason":"Warehouse count"}
                """);
        assertThat(adjusted.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(adjusted.body()).get("availableQty").asInt()).isEqualTo(6);

        HttpResponse<String> negative = send("PATCH", "/api/v1/seller/inventory/" + productId + "/stock", sellerAToken,
                """
                {"delta":-7,"reason":"Too large"}
                """);
        assertThat(negative.statusCode()).isEqualTo(409);

        // Movements ledger lists ADJUSTMENT and INITIAL_STOCK
        HttpResponse<String> movements = send("GET", "/api/v1/seller/inventory/" + productId + "/movements", sellerAToken, null);
        assertThat(movements.statusCode()).isEqualTo(200);
        JsonNode content = objectMapper.readTree(movements.body()).get("content");
        assertThat(content).hasSize(2);
    }

    @Test
    void concurrentReservationsPreventOversellUnderRealPostgreSqlContention() throws Exception {
        UUID sellerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        String sellerToken = signToken(UUID.randomUUID(), "seller@commerceadda.dev", List.of("SELLER"), sellerId);
        String systemToken = signToken(UUID.randomUUID(), "order-svc@commerceadda.dev", List.of("SYSTEM"), null);

        HttpResponse<String> init = send("PUT", "/api/v1/seller/inventory/" + productId, sellerToken,
                """
                {"sku":"CONC-STOCK-03","initialAvailableQty":3}
                """);
        assertThat(init.statusCode()).isEqualTo(201);

        int threads = 10;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            UUID orderId = UUID.randomUUID();
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await();
                String payload = """
                        {"orderId":"%s","items":[{"productId":"%s","quantity":1}]}
                        """.formatted(orderId, productId);
                return send("POST", "/api/v1/inventory/reservations", systemToken, payload).statusCode();
            };
            futures.add(pool.submit(task));
        }

        ready.await();
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        pool.shutdownNow();

        long succeeded = statuses.stream().filter(s -> s == 200).count();
        long conflicted = statuses.stream().filter(s -> s == 409).count();

        assertThat(succeeded).isEqualTo(3);
        assertThat(conflicted).isEqualTo(7);

        HttpResponse<String> after = send("GET", "/api/v1/inventory/products/" + productId, null, null);
        JsonNode afterJson = objectMapper.readTree(after.body());
        assertThat(afterJson.get("availableQty").asInt()).isZero();
        assertThat(afterJson.get("reservedQty").asInt()).isEqualTo(3);
        assertThat(afterJson.get("inStock").asBoolean()).isFalse();
    }

    @Test
    void reservationRbacIdempotencyConfirmReleaseAndExpiryWorkEndToEnd() throws Exception {
        UUID sellerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        String sellerToken = signToken(UUID.randomUUID(), "seller2@commerceadda.dev", List.of("SELLER"), sellerId);
        String customerToken = signToken(UUID.randomUUID(), "cust2@commerceadda.dev", List.of("CUSTOMER"), null);
        String opsToken = signToken(UUID.randomUUID(), "ops@commerceadda.dev", List.of("OPERATIONS"), null);

        assertThat(send("POST", "/api/v1/inventory/reservations", null, "{}").statusCode()).isEqualTo(401);
        assertThat(send("POST", "/api/v1/inventory/reservations", customerToken,
                """
                {"orderId":"%s","items":[{"productId":"%s","quantity":1}]}
                """.formatted(UUID.randomUUID(), productId)).statusCode()).isEqualTo(403);

        assertThat(send("PUT", "/api/v1/seller/inventory/" + productId, sellerToken,
                """
                {"sku":"LIFE-CYCLE-10","initialAvailableQty":10}
                """).statusCode()).isEqualTo(201);

        // Concurrent duplicate orderId retry must stay idempotent without double decrementing
        UUID confirmOrderId = UUID.randomUUID();
        String reservePayload = """
                {"orderId":"%s","items":[{"productId":"%s","quantity":3}]}
                """.formatted(confirmOrderId, productId);
        CountDownLatch latch = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<Integer> r1 = pool.submit(() -> {
            latch.await();
            return send("POST", "/api/v1/inventory/reservations", opsToken, reservePayload).statusCode();
        });
        Future<Integer> r2 = pool.submit(() -> {
            latch.await();
            return send("POST", "/api/v1/inventory/reservations", opsToken, reservePayload).statusCode();
        });
        latch.countDown();
        assertThat(r1.get()).isEqualTo(200);
        assertThat(r2.get()).isEqualTo(200);
        pool.shutdownNow();

        JsonNode afterReserve = objectMapper.readTree(
                send("GET", "/api/v1/inventory/products/" + productId, null, null).body());
        assertThat(afterReserve.get("availableQty").asInt()).isEqualTo(7);
        assertThat(afterReserve.get("reservedQty").asInt()).isEqualTo(3);

        // Confirm transitions RESERVED -> CONFIRMED and clears reservedQty permanently
        HttpResponse<String> confirmed = send(
                "POST", "/api/v1/inventory/reservations/" + confirmOrderId + "/confirm", opsToken, null);
        assertThat(confirmed.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(confirmed.body()).get("reservations").get(0).get("status").asText())
                .isEqualTo("CONFIRMED");

        JsonNode afterConfirm = objectMapper.readTree(
                send("GET", "/api/v1/inventory/products/" + productId, null, null).body());
        assertThat(afterConfirm.get("availableQty").asInt()).isEqualTo(7);
        assertThat(afterConfirm.get("reservedQty").asInt()).isZero();

        // Release on already confirmed order returns 409
        assertThat(send("POST", "/api/v1/inventory/reservations/" + confirmOrderId + "/release", opsToken, "{}").statusCode())
                .isEqualTo(409);

        // Reserve and explicitly release restores availableQty
        UUID releaseOrderId = UUID.randomUUID();
        assertThat(send("POST", "/api/v1/inventory/reservations", opsToken, """
                {"orderId":"%s","items":[{"productId":"%s","quantity":2}]}
                """.formatted(releaseOrderId, productId)).statusCode()).isEqualTo(200);

        HttpResponse<String> released = send(
                "POST", "/api/v1/inventory/reservations/" + releaseOrderId + "/release", opsToken,
                """
                {"reason":"Customer cancelled checkout"}
                """);
        assertThat(released.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(released.body()).get("reservations").get(0).get("status").asText())
                .isEqualTo("RELEASED");

        JsonNode afterRelease = objectMapper.readTree(
                send("GET", "/api/v1/inventory/products/" + productId, null, null).body());
        assertThat(afterRelease.get("availableQty").asInt()).isEqualTo(7);
        assertThat(afterRelease.get("reservedQty").asInt()).isZero();

        // Reserve then simulate TTL expiry via expires_at backdate and run expiry job
        UUID expireOrderId = UUID.randomUUID();
        assertThat(send("POST", "/api/v1/inventory/reservations", opsToken, """
                {"orderId":"%s","items":[{"productId":"%s","quantity":4}]}
                """.formatted(expireOrderId, productId)).statusCode()).isEqualTo(200);

        jdbcTemplate.update(
                "UPDATE inventory_reservations SET expires_at = ? WHERE order_id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                expireOrderId
        );

        int expiredCount = reservationService.expireStaleReservations(Instant.now());
        assertThat(expiredCount).isEqualTo(1);

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM inventory_reservations WHERE order_id = ?",
                String.class,
                expireOrderId
        );
        assertThat(status).isEqualTo(ReservationStatus.EXPIRED.name());

        JsonNode afterExpire = objectMapper.readTree(
                send("GET", "/api/v1/inventory/products/" + productId, null, null).body());
        assertThat(afterExpire.get("availableQty").asInt()).isEqualTo(7);
        assertThat(afterExpire.get("reservedQty").asInt()).isZero();
    }

    private HttpResponse<String> send(String method, String path, String bearerToken, String jsonBody) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER, "test-corr-" + UUID.randomUUID());
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        if (jsonBody != null) {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String signToken(UUID userId, String email, List<String> roles, UUID sellerId) {
        var builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("roles", roles)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)));
        if (sellerId != null) {
            builder.claim("sellerId", sellerId.toString());
        }
        return builder.signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }
}

package com.commerceadda.order;

import com.commerceadda.order.service.OrderSagaOrchestrator;
import com.commerceadda.order.web.CorrelationIdFilter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class OrderIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";
    private static final UUID SELLER_1 = UUID.fromString("11111111-1111-1111-1111-111111111001");
    private static final UUID SELLER_2 = UUID.fromString("11111111-1111-1111-1111-111111111002");
    private static final UUID PRODUCT_1 = UUID.fromString("33333333-3333-3333-3333-333333333001");
    private static final UUID PRODUCT_2 = UUID.fromString("33333333-3333-3333-3333-333333333003");
    private static final UUID ADDRESS_1 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1");

    private static final ObjectMapper STATIC_MAPPER = new ObjectMapper();
    private static final Map<UUID, Map<String, Object>> CATALOG_PRODUCTS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> RECONCILE_PAYMENT_STATUS = new ConcurrentHashMap<>();
    private static final AtomicReference<String> PAYMENT_MODE = new AtomicReference<>("SUCCEEDED");
    private static final AtomicInteger PAYMENT_DELAY_MS = new AtomicInteger(0);
    private static final AtomicInteger RESERVE_CALLS = new AtomicInteger(0);
    private static final AtomicInteger CONFIRM_CALLS = new AtomicInteger(0);
    private static final AtomicInteger RELEASE_CALLS = new AtomicInteger(0);
    private static final AtomicInteger PAYMENT_INTENT_CALLS = new AtomicInteger(0);
    private static final AtomicInteger CART_CLEAR_CALLS = new AtomicInteger(0);
    private static final AtomicReference<String> LAST_PAYMENT_CORR_ID = new AtomicReference<>();

    private static HttpServer downstreamStub;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrderSagaOrchestrator orchestrator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startStub() throws IOException {
        downstreamStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstreamStub.createContext("/", OrderIntegrationTest::handleStubRequest);
        downstreamStub.start();
    }

    @AfterAll
    static void stopStub() {
        if (downstreamStub != null) {
            downstreamStub.stop(0);
        }
    }

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        String baseUrl = "http://127.0.0.1:" + downstreamStub.getAddress().getPort();
        registry.add("app.clients.catalog-url", () -> baseUrl);
        registry.add("app.clients.cart-url", () -> baseUrl);
        registry.add("app.clients.inventory-url", () -> baseUrl);
        registry.add("app.clients.identity-url", () -> baseUrl);
        registry.add("app.clients.payment-url", () -> baseUrl);
        registry.add("app.clients.connect-timeout-ms", () -> "500");
        registry.add("app.clients.read-timeout-ms", () -> "800");
        registry.add("app.order.saga-recovery-delay-seconds", () -> "1");
    }

    @BeforeEach
    void resetStubs() {
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
        CATALOG_PRODUCTS.clear();
        RECONCILE_PAYMENT_STATUS.clear();
        PAYMENT_MODE.set("SUCCEEDED");
        PAYMENT_DELAY_MS.set(0);
        RESERVE_CALLS.set(0);
        CONFIRM_CALLS.set(0);
        RELEASE_CALLS.set(0);
        PAYMENT_INTENT_CALLS.set(0);
        CART_CLEAR_CALLS.set(0);
        LAST_PAYMENT_CORR_ID.set(null);

        CATALOG_PRODUCTS.put(PRODUCT_1, Map.of(
                "id", PRODUCT_1,
                "sellerId", SELLER_1,
                "sku", "CA-AUDIO-001",
                "title", "Wireless Headphones",
                "slug", "wireless-headphones",
                "price", new BigDecimal("1200.00"),
                "currency", "INR",
                "active", true,
                "images", List.of(Map.of("id", UUID.randomUUID(), "url", "https://cdn.commerceadda.dev/h1.jpg",
                        "altText", "Headphones", "displayOrder", 0, "primary", true))
        ));
        CATALOG_PRODUCTS.put(PRODUCT_2, Map.of(
                "id", PRODUCT_2,
                "sellerId", SELLER_2,
                "sku", "CA-HOME-003",
                "title", "Smart Kettle",
                "slug", "smart-kettle",
                "price", new BigDecimal("500.00"),
                "currency", "INR",
                "active", true,
                "images", List.of()
        ));
    }

    @Test
    void checkoutFromCartSplitsMultiSellerSubOrdersEnforcesIdempotencyAndSellerFulfillment() throws Exception {
        UUID buyerId = UUID.randomUUID();
        UUID otherBuyerId = UUID.randomUUID();
        String buyerToken = signToken(buyerId, "buyer@commerceadda.dev", List.of("CUSTOMER"), null);
        String otherBuyerToken = signToken(otherBuyerId, "other@commerceadda.dev", List.of("CUSTOMER"), null);
        String seller1Token = signToken(UUID.randomUUID(), "s1@commerceadda.dev", List.of("SELLER"), SELLER_1);
        String seller2Token = signToken(UUID.randomUUID(), "s2@commerceadda.dev", List.of("SELLER"), SELLER_2);

        String checkoutBody = """
                {
                  "shippingAddressId": "%s",
                  "paymentMethod": "CARD"
                }
                """.formatted(ADDRESS_1);

        // Missing Idempotency-Key fails 400; SELLER role fails 403
        assertThat(send("POST", "/api/v1/orders", buyerToken, null, checkoutBody, "corr-no-idemp").statusCode())
                .isEqualTo(400);
        assertThat(send("POST", "/api/v1/orders", seller1Token, "idemp-forbidden", checkoutBody, "corr-rbac").statusCode())
                .isEqualTo(403);

        // Execute multi-seller cart checkout with explicit Idempotency-Key & X-Correlation-Id
        String idempKey = "checkout-multi-" + UUID.randomUUID();
        HttpResponse<String> created = send("POST", "/api/v1/orders", buyerToken, idempKey, checkoutBody, "corr-order-1");
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode order = objectMapper.readTree(created.body());
        String orderId = order.get("id").asText();

        assertThat(order.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(order.get("sellerSubOrders")).hasSize(2);
        // Product 1: 1200 + 216 tax + 0 shipping = 1416.00; Product 2: 500 + 90 tax + 49 shipping = 639.00; Total = 2055.00
        assertThat(order.get("subtotalAmount").decimalValue()).isEqualByComparingTo("1700.00");
        assertThat(order.get("taxAmount").decimalValue()).isEqualByComparingTo("306.00");
        assertThat(order.get("shippingAmount").decimalValue()).isEqualByComparingTo("49.00");
        assertThat(order.get("totalAmount").decimalValue()).isEqualByComparingTo("2055.00");
        assertThat(order.get("shippingAddress").get("city").asText()).isEqualTo("Bengaluru");
        assertThat(CART_CLEAR_CALLS.get()).isEqualTo(1);
        assertThat(CONFIRM_CALLS.get()).isEqualTo(1);
        assertThat(LAST_PAYMENT_CORR_ID.get()).isEqualTo("corr-order-1");

        // Verify Outbox events were written in order_db
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ?",
                Integer.class,
                UUID.fromString(orderId)
        );
        assertThat(outboxCount).isGreaterThanOrEqualTo(5);

        // Idempotent replay with same key & payload returns SAME order with zero new downstream calls
        HttpResponse<String> replay = send("POST", "/api/v1/orders", buyerToken, idempKey, checkoutBody, "corr-order-replay");
        assertThat(replay.statusCode()).isEqualTo(201);
        assertThat(objectMapper.readTree(replay.body()).get("id").asText()).isEqualTo(orderId);
        assertThat(RESERVE_CALLS.get()).isEqualTo(1);
        assertThat(PAYMENT_INTENT_CALLS.get()).isEqualTo(1);

        // Reuse same Idempotency-Key with DIFFERENT payload -> 409 Conflict
        String alteredBody = """
                {
                  "shippingAddressId": "%s",
                  "paymentMethod": "UPI"
                }
                """.formatted(ADDRESS_1);
        assertThat(send("POST", "/api/v1/orders", buyerToken, idempKey, alteredBody, "corr-mismatch").statusCode())
                .isEqualTo(409);

        // IDOR check: another customer cannot view this order
        assertThat(send("GET", "/api/v1/orders/" + orderId, otherBuyerToken, null, null, null).statusCode())
                .isEqualTo(403);

        // Seller 1 lists & fulfills their sub-order while Seller 2 gets 403 trying to mutate Seller 1's sub-order
        HttpResponse<String> s1Orders = send("GET", "/api/v1/seller/orders", seller1Token, null, null, null);
        assertThat(s1Orders.statusCode()).isEqualTo(200);
        String subOrder1Id = objectMapper.readTree(s1Orders.body()).get("content").get(0).get("id").asText();

        assertThat(send("PATCH", "/api/v1/seller/orders/" + subOrder1Id + "/status", seller2Token, null,
                """
                {"status":"PACKING"}
                """, null).statusCode()).isEqualTo(403);

        assertThat(send("PATCH", "/api/v1/seller/orders/" + subOrder1Id + "/status", seller1Token, null,
                """
                {"status":"PACKING"}
                """, null).statusCode()).isEqualTo(200);
        HttpResponse<String> shipped = send("PATCH", "/api/v1/seller/orders/" + subOrder1Id + "/status", seller1Token, null,
                """
                {"status":"SHIPPED","trackingNumber":"TRK-9911","carrier":"BlueDart"}
                """, null);
        assertThat(shipped.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(shipped.body()).get("trackingNumber").asText()).isEqualTo("TRK-9911");
    }

    @Test
    void paymentFailureCompensatesInventoryAndUnknownTimeoutRecoversSafely() throws Exception {
        UUID buyerId = UUID.randomUUID();
        String buyerToken = signToken(buyerId, "recovery@commerceadda.dev", List.of("CUSTOMER"), null);
        String opsToken = signToken(UUID.randomUUID(), "ops@commerceadda.dev", List.of("OPERATIONS"), null);

        // 1. Direct payment FAILED triggers inventory compensation -> CANCELLED
        PAYMENT_MODE.set("FAILED");
        String body = """
                {
                  "shippingAddress": {
                    "label": "Office",
                    "recipientName": "Aditya",
                    "phone": "9999999999",
                    "line1": "MG Road",
                    "city": "Bengaluru",
                    "state": "KA",
                    "postalCode": "560001",
                    "country": "IN"
                  },
                  "items": [{"productId": "%s", "quantity": 1}],
                  "paymentMethod": "CARD"
                }
                """.formatted(PRODUCT_1);

        HttpResponse<String> declinedRes = send("POST", "/api/v1/orders", buyerToken, "idemp-fail-" + UUID.randomUUID(), body, null);
        assertThat(declinedRes.statusCode()).isEqualTo(201);
        assertThat(objectMapper.readTree(declinedRes.body()).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(RELEASE_CALLS.get()).isEqualTo(1);

        // 2. Payment timeout triggers PAYMENT_UNKNOWN without releasing stock, then reconciles to CONFIRMED
        PAYMENT_MODE.set("SUCCEEDED");
        PAYMENT_DELAY_MS.set(1300); // exceeds 800ms read timeout
        RELEASE_CALLS.set(0);

        HttpResponse<String> timeoutRes = send("POST", "/api/v1/orders", buyerToken, "idemp-timeout-" + UUID.randomUUID(), body, null);
        assertThat(timeoutRes.statusCode()).isEqualTo(201);
        JsonNode unknownOrder = objectMapper.readTree(timeoutRes.body());
        UUID unknownOrderId = UUID.fromString(unknownOrder.get("id").asText());
        assertThat(unknownOrder.get("status").asText()).isEqualTo("PAYMENT_UNKNOWN");
        assertThat(unknownOrder.get("saga").get("currentStep").asText()).isEqualTo("PAYMENT_RECONCILIATION");
        assertThat(RELEASE_CALLS.get()).isZero();

        // Customer cannot cancel while payment reconciliation is pending
        assertThat(send("POST", "/api/v1/orders/" + unknownOrderId + "/cancel", buyerToken, null, "{}", null).statusCode())
                .isEqualTo(409);

        // Payment actually succeeded asynchronously; ops manual reconciliation transitions to CONFIRMED
        PAYMENT_DELAY_MS.set(0);
        RECONCILE_PAYMENT_STATUS.put(unknownOrderId, "SUCCEEDED");
        HttpResponse<String> reconciled = send(
                "POST", "/api/v1/admin/orders/" + unknownOrderId + "/reconcile", opsToken, null, null, null);
        assertThat(reconciled.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(reconciled.body()).get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(CONFIRM_CALLS.get()).isGreaterThanOrEqualTo(1);

        // 3. Second timeout later reconciled by scheduler -> FAILED -> COMPENSATING -> CANCELLED
        PAYMENT_DELAY_MS.set(1300);
        RELEASE_CALLS.set(0);
        HttpResponse<String> timeoutRes2 = send(
                "POST", "/api/v1/orders", buyerToken, "idemp-timeout-fail-" + UUID.randomUUID(), body, null);
        UUID unknownOrderId2 = UUID.fromString(objectMapper.readTree(timeoutRes2.body()).get("id").asText());
        assertThat(objectMapper.readTree(timeoutRes2.body()).get("status").asText()).isEqualTo("PAYMENT_UNKNOWN");

        PAYMENT_DELAY_MS.set(0);
        RECONCILE_PAYMENT_STATUS.put(unknownOrderId2, "FAILED");
        int recovered = orchestrator.recoverDueSagas(Instant.now().plusSeconds(10));
        assertThat(recovered).isEqualTo(1);
        assertThat(RELEASE_CALLS.get()).isEqualTo(1);

        HttpResponse<String> afterCompensated = send(
                "GET", "/api/v1/admin/orders/" + unknownOrderId2, opsToken, null, null, null);
        assertThat(objectMapper.readTree(afterCompensated.body()).get("status").asText()).isEqualTo("CANCELLED");
    }

    private static void handleStubRequest(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        if ("/api/v1/users/me/addresses".equals(path)) {
            writeJson(exchange, 200, List.of(new com.commerceadda.order.client.IdentityClient.AddressSnapshot(
                    ADDRESS_1,
                    "Home",
                    "Aditya",
                    "9876543210",
                    "Indiranagar 100ft Rd",
                    "",
                    "Bengaluru",
                    "KA",
                    "560038",
                    "IN",
                    true
            )));
            return;
        }

        if ("/api/v1/cart".equals(path)) {
            if ("DELETE".equals(method)) {
                CART_CLEAR_CALLS.incrementAndGet();
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            writeJson(exchange, 200, Map.of(
                    "cartId", UUID.randomUUID(),
                    "userId", UUID.randomUUID(),
                    "items", List.of(
                            Map.of("productId", PRODUCT_1, "quantity", 1),
                            Map.of("productId", PRODUCT_2, "quantity", 1)
                    )
            ));
            return;
        }

        if ("/api/v1/products/batch".equals(path)) {
            String query = exchange.getRequestURI().getQuery();
            List<Map<String, Object>> list = Arrays.stream(query.replace("ids=", "").split(","))
                    .map(UUID::fromString)
                    .map(CATALOG_PRODUCTS::get)
                    .filter(p -> p != null)
                    .toList();
            writeJson(exchange, 200, list);
            return;
        }

        if ("/api/v1/inventory/reservations".equals(path)) {
            RESERVE_CALLS.incrementAndGet();
            writeJson(exchange, 200, Map.of("reservations", List.of()));
            return;
        }

        if (path.startsWith("/api/v1/inventory/reservations/") && path.endsWith("/confirm")) {
            CONFIRM_CALLS.incrementAndGet();
            writeJson(exchange, 200, Map.of("reservations", List.of()));
            return;
        }

        if (path.startsWith("/api/v1/inventory/reservations/") && path.endsWith("/release")) {
            RELEASE_CALLS.incrementAndGet();
            writeJson(exchange, 200, Map.of("reservations", List.of()));
            return;
        }

        if ("/api/v1/payments/intents".equals(path)) {
            PAYMENT_INTENT_CALLS.incrementAndGet();
            LAST_PAYMENT_CORR_ID.set(exchange.getRequestHeaders().getFirst(CorrelationIdFilter.CORRELATION_ID_HEADER));
            int delay = PAYMENT_DELAY_MS.get();
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            String mode = PAYMENT_MODE.get();
            UUID paymentId = UUID.randomUUID();
            if ("FAILED".equals(mode)) {
                writeJson(exchange, 402, Map.of("status", "FAILED", "detail", "Card declined by issuer"));
                return;
            }
            writeJson(exchange, 200, Map.of(
                    "paymentId", paymentId,
                    "orderId", UUID.randomUUID(),
                    "status", mode,
                    "providerReference", "pay_ref_" + paymentId.toString().substring(0, 8),
                    "failureReason", ""
            ));
            return;
        }

        if (path.startsWith("/api/v1/payments/orders/")) {
            UUID orderId = UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
            String resolved = RECONCILE_PAYMENT_STATUS.getOrDefault(orderId, "UNKNOWN");
            writeJson(exchange, 200, Map.of(
                    "paymentId", UUID.randomUUID(),
                    "orderId", orderId,
                    "status", resolved,
                    "providerReference", "reconciled_" + orderId.toString().substring(0, 6),
                    "failureReason", "FAILED".equals(resolved) ? "Confirmed failure during reconciliation" : ""
            ));
            return;
        }

        writeJson(exchange, 404, Map.of("status", 404, "detail", "Unhandled stub path: " + path));
    }

    private static void writeJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = STATIC_MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private HttpResponse<String> send(
            String method,
            String path,
            String bearerToken,
            String idempotencyKey,
            String jsonBody,
            String correlationId
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER,
                        correlationId != null ? correlationId : "ord-corr-" + UUID.randomUUID());
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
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

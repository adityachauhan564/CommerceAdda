package com.commerceadda.cart;

import com.commerceadda.cart.web.CorrelationIdFilter;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class CartIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";
    private static final UUID SELLER_1 = UUID.fromString("11111111-1111-1111-1111-111111111001");
    private static final UUID SELLER_2 = UUID.fromString("11111111-1111-1111-1111-111111111002");
    private static final UUID PRODUCT_1 = UUID.fromString("33333333-3333-3333-3333-333333333001");
    private static final UUID PRODUCT_2 = UUID.fromString("33333333-3333-3333-3333-333333333003");
    private static final UUID INACTIVE_PRODUCT = UUID.fromString("33333333-3333-3333-3333-333333333099");

    private static final ObjectMapper STATIC_MAPPER = new ObjectMapper();
    private static final Map<UUID, StubProduct> PRODUCTS = new ConcurrentHashMap<>();
    private static final Map<UUID, StubInventory> STOCK = new ConcurrentHashMap<>();
    private static final AtomicReference<String> LAST_CATALOG_CORR_ID = new AtomicReference<>();
    private static final AtomicReference<String> LAST_INVENTORY_CORR_ID = new AtomicReference<>();
    private static final AtomicInteger CATALOG_DELAY_MS = new AtomicInteger(0);

    private static HttpServer catalogStub;
    private static HttpServer inventoryStub;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startDownstreamStubs() throws IOException {
        catalogStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        catalogStub.createContext("/api/v1/products", CartIntegrationTest::handleCatalogRequest);
        catalogStub.start();

        inventoryStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        inventoryStub.createContext("/api/v1/inventory", CartIntegrationTest::handleInventoryRequest);
        inventoryStub.start();
    }

    @AfterAll
    static void stopDownstreamStubs() {
        if (catalogStub != null) {
            catalogStub.stop(0);
        }
        if (inventoryStub != null) {
            inventoryStub.stop(0);
        }
    }

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("app.clients.catalog-url", () -> "http://127.0.0.1:" + catalogStub.getAddress().getPort());
        registry.add("app.clients.inventory-url", () -> "http://127.0.0.1:" + inventoryStub.getAddress().getPort());
        registry.add("app.clients.connect-timeout-ms", () -> "500");
        registry.add("app.clients.read-timeout-ms", () -> "600");
    }

    @BeforeEach
    void resetStubState() {
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
        CATALOG_DELAY_MS.set(0);
        LAST_CATALOG_CORR_ID.set(null);
        LAST_INVENTORY_CORR_ID.set(null);
        PRODUCTS.clear();
        STOCK.clear();

        PRODUCTS.put(PRODUCT_1, new StubProduct(
                PRODUCT_1, SELLER_1, "CA-AUDIO-001", "Wireless Headphones", "wireless-headphones",
                new BigDecimal("1499.00"), "INR", true,
                List.of(Map.of("id", UUID.randomUUID(), "url", "https://cdn.commerceadda.dev/p1.jpg",
                        "altText", "Headphones", "displayOrder", 0, "primary", true))
        ));
        PRODUCTS.put(PRODUCT_2, new StubProduct(
                PRODUCT_2, SELLER_2, "CA-HOME-003", "Smart Kettle", "smart-kettle",
                new BigDecimal("2500.00"), "INR", true, List.of()
        ));

        STOCK.put(PRODUCT_1, new StubInventory(PRODUCT_1, SELLER_1, "CA-AUDIO-001", 5, 0, true));
        STOCK.put(PRODUCT_2, new StubInventory(PRODUCT_2, SELLER_2, "CA-HOME-003", 10, 0, true));
    }

    @Test
    void enforcesCustomerRoleAndIsolationBetweenUsers() throws Exception {
        String sellerToken = signToken(UUID.randomUUID(), "seller@commerceadda.dev", List.of("SELLER"));
        String customerAToken = signToken(UUID.randomUUID(), "custA@commerceadda.dev", List.of("CUSTOMER"));
        String customerBToken = signToken(UUID.randomUUID(), "custB@commerceadda.dev", List.of("CUSTOMER"));

        assertThat(send("GET", "/api/v1/cart", null, null, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/v1/cart", sellerToken, null, null).statusCode()).isEqualTo(403);

        HttpResponse<String> addA = send("POST", "/api/v1/cart/items", customerAToken,
                """
                {"productId":"%s","quantity":1}
                """.formatted(PRODUCT_1), "corr-isolation-1");
        assertThat(addA.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(addA.body()).get("totalItems").asInt()).isEqualTo(1);

        HttpResponse<String> cartB = send("GET", "/api/v1/cart", customerBToken, null, null);
        assertThat(cartB.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(cartB.body()).get("totalItems").asInt()).isZero();
    }

    @Test
    void fullCartLifecycleEnrichmentValidationAndCorrelationPropagation() throws Exception {
        String customerToken = signToken(UUID.randomUUID(), "shopper@commerceadda.dev", List.of("CUSTOMER"));

        // Add Product 1 qty 2 with explicit X-Correlation-Id
        HttpResponse<String> firstAdd = send("POST", "/api/v1/cart/items", customerToken,
                """
                {"productId":"%s","quantity":2}
                """.formatted(PRODUCT_1), "corr-cart-add-1");
        assertThat(firstAdd.statusCode()).isEqualTo(200);
        assertThat(LAST_CATALOG_CORR_ID.get()).isEqualTo("corr-cart-add-1");
        assertThat(LAST_INVENTORY_CORR_ID.get()).isEqualTo("corr-cart-add-1");

        // Add Product 1 qty 1 more -> increments existing item to 3
        HttpResponse<String> secondAdd = send("POST", "/api/v1/cart/items", customerToken,
                """
                {"productId":"%s","quantity":1}
                """.formatted(PRODUCT_1), "corr-cart-add-2");
        assertThat(secondAdd.statusCode()).isEqualTo(200);
        JsonNode afterUpsert = objectMapper.readTree(secondAdd.body());
        assertThat(afterUpsert.get("totalQuantity").asInt()).isEqualTo(3);

        // Add Product 2 from Seller 2 -> groups cleanly into 2 sellerGroups
        HttpResponse<String> multiSeller = send("POST", "/api/v1/cart/items", customerToken,
                """
                {"productId":"%s","quantity":1}
                """.formatted(PRODUCT_2), "corr-cart-add-3");
        assertThat(multiSeller.statusCode()).isEqualTo(200);
        JsonNode cartJson = objectMapper.readTree(multiSeller.body());
        assertThat(cartJson.get("sellerGroups")).hasSize(2);
        assertThat(cartJson.get("grandTotal").decimalValue()).isEqualByComparingTo("6997.00");

        // Reject adding beyond available stock (5)
        HttpResponse<String> overStock = send("POST", "/api/v1/cart/items", customerToken,
                """
                {"productId":"%s","quantity":4}
                """.formatted(PRODUCT_1), null);
        assertThat(overStock.statusCode()).isEqualTo(409);

        // Reject missing/inactive product from Catalog
        HttpResponse<String> inactive = send("POST", "/api/v1/cart/items", customerToken,
                """
                {"productId":"%s","quantity":1}
                """.formatted(INACTIVE_PRODUCT), null);
        assertThat(inactive.statusCode()).isEqualTo(404);

        // Validate cart while stock is sufficient -> valid = true
        HttpResponse<String> validCheck = send("POST", "/api/v1/cart/validate", customerToken, "", null);
        assertThat(validCheck.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(validCheck.body()).get("valid").asBoolean()).isTrue();

        // Simulate concurrent stock depletion downstream: GET cart succeeds gracefully, validate reports issue
        STOCK.put(PRODUCT_1, new StubInventory(PRODUCT_1, SELLER_1, "CA-AUDIO-001", 1, 4, true));
        HttpResponse<String> depletedCheck = send("POST", "/api/v1/cart/validate", customerToken, "", null);
        assertThat(depletedCheck.statusCode()).isEqualTo(200);
        JsonNode invalidJson = objectMapper.readTree(depletedCheck.body());
        assertThat(invalidJson.get("valid").asBoolean()).isFalse();
        assertThat(invalidJson.get("issues").get(0).get("code").asText()).isEqualTo("INSUFFICIENT_STOCK");

        // Update qty to 1, remove Product 2, and clear cart
        HttpResponse<String> updated = send("PUT", "/api/v1/cart/items/" + PRODUCT_1, customerToken,
                """
                {"quantity":1}
                """, null);
        assertThat(updated.statusCode()).isEqualTo(200);

        HttpResponse<String> removed = send("DELETE", "/api/v1/cart/items/" + PRODUCT_2, customerToken, null, null);
        assertThat(removed.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(removed.body()).get("totalItems").asInt()).isEqualTo(1);

        HttpResponse<String> cleared = send("DELETE", "/api/v1/cart", customerToken, null, null);
        assertThat(cleared.statusCode()).isEqualTo(204);

        HttpResponse<String> empty = send("GET", "/api/v1/cart", customerToken, null, null);
        assertThat(empty.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(empty.body()).get("totalItems").asInt()).isZero();
    }

    @Test
    void downstreamTimeoutReturns503ServiceUnavailableProblemDetail() throws Exception {
        String customerToken = signToken(UUID.randomUUID(), "timeout@commerceadda.dev", List.of("CUSTOMER"));
        CATALOG_DELAY_MS.set(950);

        HttpResponse<String> res = send("POST", "/api/v1/cart/items", customerToken,
                """
                {"productId":"%s","quantity":1}
                """.formatted(PRODUCT_1), "corr-timeout-1");

        assertThat(res.statusCode()).isEqualTo(503);
        JsonNode problem = objectMapper.readTree(res.body());
        assertThat(problem.get("status").asInt()).isEqualTo(503);
        assertThat(problem.get("correlationId").asText()).isEqualTo("corr-timeout-1");
    }

    private static void handleCatalogRequest(HttpExchange exchange) throws IOException {
        LAST_CATALOG_CORR_ID.set(exchange.getRequestHeaders().getFirst(CorrelationIdFilter.CORRELATION_ID_HEADER));
        int delay = CATALOG_DELAY_MS.get();
        if (delay > 0) {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        String path = exchange.getRequestURI().getPath();
        if (path.endsWith("/batch")) {
            String query = exchange.getRequestURI().getQuery();
            List<StubProduct> matched = parseIdsQuery(query, "ids").stream()
                    .map(PRODUCTS::get)
                    .filter(p -> p != null && p.active())
                    .toList();
            writeJson(exchange, 200, matched);
            return;
        }
        String idStr = path.substring(path.lastIndexOf('/') + 1);
        UUID productId = UUID.fromString(idStr);
        StubProduct product = PRODUCTS.get(productId);
        if (product == null || !product.active()) {
            writeJson(exchange, 404, Map.of("status", 404, "detail", "Product not found"));
            return;
        }
        writeJson(exchange, 200, product);
    }

    private static void handleInventoryRequest(HttpExchange exchange) throws IOException {
        LAST_INVENTORY_CORR_ID.set(exchange.getRequestHeaders().getFirst(CorrelationIdFilter.CORRELATION_ID_HEADER));
        String path = exchange.getRequestURI().getPath();
        if (path.endsWith("/availability")) {
            String query = exchange.getRequestURI().getQuery();
            List<StubInventory> matched = parseIdsQuery(query, "productIds").stream()
                    .map(STOCK::get)
                    .filter(s -> s != null)
                    .toList();
            writeJson(exchange, 200, matched);
            return;
        }
        String idStr = path.substring(path.lastIndexOf('/') + 1);
        UUID productId = UUID.fromString(idStr);
        StubInventory stock = STOCK.get(productId);
        if (stock == null) {
            writeJson(exchange, 404, Map.of("status", 404, "detail", "Inventory not found"));
            return;
        }
        writeJson(exchange, 200, stock);
    }

    private static List<UUID> parseIdsQuery(String query, String param) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2 && kv[0].equals(param) && !kv[1].isBlank()) {
                return Arrays.stream(kv[1].split(","))
                        .map(String::trim)
                        .filter(s -> !s.isBlank())
                        .map(UUID::fromString)
                        .toList();
            }
        }
        return List.of();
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
            String jsonBody,
            String correlationId
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER,
                        correlationId != null ? correlationId : "cart-corr-" + UUID.randomUUID());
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

    private String signToken(UUID userId, String email, List<String> roles) {
        return Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("roles", roles)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private record StubProduct(
            UUID id,
            UUID sellerId,
            String sku,
            String title,
            String slug,
            BigDecimal price,
            String currency,
            boolean active,
            List<Map<String, Object>> images
    ) {
    }

    private record StubInventory(
            UUID productId,
            UUID sellerId,
            String sku,
            int availableQty,
            int reservedQty,
            boolean inStock
    ) {
    }
}

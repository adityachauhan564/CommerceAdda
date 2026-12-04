package com.commerceadda.gateway;

import com.commerceadda.gateway.filter.CorrelationIdWebFilter;
import com.commerceadda.gateway.filter.GatewayJwtAuthWebFilter;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class ApiGatewayIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    private static HttpServer downstreamStub;
    private static final AtomicReference<Map<String, List<String>>> LAST_DOWNSTREAM_HEADERS = new AtomicReference<>();

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startDownstreamStub() throws IOException {
        downstreamStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstreamStub.createContext("/", exchange -> {
            Map<String, List<String>> headersCopy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            headersCopy.putAll(exchange.getRequestHeaders());
            LAST_DOWNSTREAM_HEADERS.set(headersCopy);
            byte[] body = ("{\"proxiedPath\":\"" + exchange.getRequestURI().getPath() + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        downstreamStub.start();
    }

    @AfterAll
    static void stopDownstreamStub() {
        if (downstreamStub != null) {
            downstreamStub.stop(0);
        }
    }

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        String stubUrl = "http://127.0.0.1:" + downstreamStub.getAddress().getPort();
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getFirstMappedPort());
        registry.add("IDENTITY_SERVICE_URL", () -> stubUrl);
        registry.add("CATALOG_SERVICE_URL", () -> stubUrl);
        registry.add("CART_SERVICE_URL", () -> stubUrl);
        registry.add("INVENTORY_SERVICE_URL", () -> stubUrl);
        registry.add("ORDER_SERVICE_URL", () -> stubUrl);
        registry.add("app.jwt.secret", () -> JWT_SECRET);
        registry.add("AUTH_RATE_LIMIT_REPLENISH", () -> "1");
        registry.add("AUTH_RATE_LIMIT_BURST", () -> "3");
    }

    @Test
    void stripsSpoofedHeadersAndInjectsTrustedIdentityHeaders() {
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        String sellerToken = signToken(userId, "vendor@commerceadda.dev", List.of("CUSTOMER", "SELLER"), sellerId);

        // Public catalog call strips spoofed X-User-* headers
        webTestClient.get()
                .uri("/api/v1/products/featured")
                .header(GatewayJwtAuthWebFilter.USER_ID_HEADER, "spoofed-user")
                .header(GatewayJwtAuthWebFilter.USER_ROLES_HEADER, "ADMIN")
                .header(GatewayJwtAuthWebFilter.SELLER_ID_HEADER, "spoofed-seller")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(CorrelationIdWebFilter.CORRELATION_ID_HEADER);

        Map<String, List<String>> publicHeaders = LAST_DOWNSTREAM_HEADERS.get();
        assertThat(publicHeaders).doesNotContainKeys(
                GatewayJwtAuthWebFilter.USER_ID_HEADER,
                GatewayJwtAuthWebFilter.USER_ROLES_HEADER,
                GatewayJwtAuthWebFilter.SELLER_ID_HEADER
        );

        // Authenticated request strips spoofed ADMIN header and injects verified JWT claims
        webTestClient.get()
                .uri("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerToken)
                .header(GatewayJwtAuthWebFilter.USER_ROLES_HEADER, "ADMIN")
                .header(CorrelationIdWebFilter.CORRELATION_ID_HEADER, "corr-gateway-1")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(CorrelationIdWebFilter.CORRELATION_ID_HEADER, "corr-gateway-1");

        Map<String, List<String>> authHeaders = LAST_DOWNSTREAM_HEADERS.get();
        assertThat(authHeaders.get(GatewayJwtAuthWebFilter.USER_ID_HEADER)).containsExactly(userId.toString());
        assertThat(authHeaders.get(GatewayJwtAuthWebFilter.USER_ROLES_HEADER)).containsExactly("CUSTOMER,SELLER");
        assertThat(authHeaders.get(GatewayJwtAuthWebFilter.SELLER_ID_HEADER)).containsExactly(sellerId.toString());
        assertThat(authHeaders.get(CorrelationIdWebFilter.CORRELATION_ID_HEADER)).containsExactly("corr-gateway-1");
    }

    @Test
    void enforcesAuthenticationRbacCorsAndRfc7807Errors() {
        String customerToken = signToken(UUID.randomUUID(), "cust@commerceadda.dev", List.of("CUSTOMER"), null);
        String opsToken = signToken(UUID.randomUUID(), "ops@commerceadda.dev", List.of("OPERATIONS"), null);

        // Unauthenticated call to protected route returns RFC 7807 401
        webTestClient.get()
                .uri("/api/v1/orders/123")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectHeader().exists(CorrelationIdWebFilter.CORRELATION_ID_HEADER)
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.correlationId").isNotEmpty();

        // CUSTOMER forbidden from /api/v1/admin/users and /api/v1/seller/products
        webTestClient.get()
                .uri("/api/v1/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(403);

        webTestClient.get()
                .uri("/api/v1/seller/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden();

        // OPERATIONS allowed on /api/v1/admin/sellers, forbidden on /api/v1/admin/users
        webTestClient.get()
                .uri("/api/v1/admin/sellers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + opsToken)
                .exchange()
                .expectStatus().isOk();

        webTestClient.get()
                .uri("/api/v1/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + opsToken)
                .exchange()
                .expectStatus().isForbidden();

        // Public inventory availability reads succeed without JWT
        webTestClient.get()
                .uri("/api/v1/inventory/products/33333333-3333-3333-3333-333333330001")
                .header(GatewayJwtAuthWebFilter.USER_ROLES_HEADER, "ADMIN")
                .exchange()
                .expectStatus().isOk();
        assertThat(LAST_DOWNSTREAM_HEADERS.get()).doesNotContainKeys(GatewayJwtAuthWebFilter.USER_ROLES_HEADER);

        webTestClient.get()
                .uri("/api/v1/inventory/availability?productIds=33333333-3333-3333-3333-333333330001")
                .exchange()
                .expectStatus().isOk();

        // Reservation mutation requires ADMIN, OPERATIONS, or SYSTEM role
        webTestClient.post()
                .uri("/api/v1/inventory/reservations")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.post()
                .uri("/api/v1/inventory/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden();

        webTestClient.post()
                .uri("/api/v1/inventory/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + opsToken)
                .exchange()
                .expectStatus().isOk();

        // CORS preflight allows configured React dev origin
        webTestClient.options()
                .uri("/api/v1/products")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173")
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");

        // Unknown route returns RFC 7807 404
        webTestClient.get()
                .uri("/api/v1/unknown-endpoint")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(404)
                .jsonPath("$.correlationId").isNotEmpty();
    }

    @Test
    void enforcesRedisRateLimitingWithRfc7807TooManyRequests() {
        boolean observedRateLimit = false;
        for (int i = 0; i < 10; i++) {
            var result = webTestClient.post()
                    .uri("/api/v1/auth/login")
                    .header("X-Forwarded-For", "198.51.100.250")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue("{\"email\":\"rate@commerceadda.dev\",\"password\":\"Password1!\"}")
                    .exchange()
                    .returnResult(String.class);

            if (result.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
                observedRateLimit = true;
                String body = result.getResponseBody().blockFirst();
                assertThat(body).contains("\"status\":429").contains("correlationId");
                break;
            }
            assertThat(result.getStatus()).isEqualTo(HttpStatus.OK);
        }
        assertThat(observedRateLimit).isTrue();
    }

    private String signToken(UUID userId, String email, List<String> roles, UUID sellerId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        var builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("roles", roles)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(key);
        if (sellerId != null) {
            builder.claim("sellerId", sellerId.toString());
        }
        return builder.compact();
    }
}

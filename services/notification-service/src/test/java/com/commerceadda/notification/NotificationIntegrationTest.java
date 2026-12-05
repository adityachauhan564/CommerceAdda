package com.commerceadda.notification;

import com.commerceadda.notification.web.CorrelationIdFilter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class NotificationIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void enforcesRbacIdorPreferencesAndNotificationHistory() throws Exception {
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        String userAToken = signToken(userA, "usera@commerceadda.dev", List.of("CUSTOMER"));
        String userBToken = signToken(userB, "userb@commerceadda.dev", List.of("CUSTOMER"));
        String adminToken = signToken(UUID.randomUUID(), "admin@commerceadda.dev", List.of("ADMIN"));

        String orderTriggerBody = """
                {
                  "userId": "%s",
                  "orderId": "%s",
                  "category": "ORDER",
                  "template": "ORDER_CONFIRMED",
                  "title": "Order Confirmed: CA-1001",
                  "message": "Your order CA-1001 is confirmed.",
                  "recipientEmail": "usera@commerceadda.dev"
                }
                """.formatted(userA, orderId);

        // RBAC enforcement
        assertThat(send("GET", "/api/v1/notifications", null, null).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/api/v1/admin/notifications/send", userAToken, orderTriggerBody).statusCode())
                .isEqualTo(403);
        assertThat(send("GET", "/api/v1/admin/notifications", userAToken, null).statusCode()).isEqualTo(403);

        // Admin dispatches notification (creates IN_APP + EMAIL SENT)
        HttpResponse<String> sendRes = send("POST", "/api/v1/admin/notifications/send", adminToken, orderTriggerBody);
        assertThat(sendRes.statusCode()).isEqualTo(202);
        assertThat(sendRes.headers().firstValue(CorrelationIdFilter.CORRELATION_ID_HEADER)).isPresent();
        JsonNode sentArray = objectMapper.readTree(sendRes.body());
        assertThat(sentArray).hasSize(2);
        String inAppId = sentArray.get(0).get("id").asText();

        // User A inbox & unread count
        HttpResponse<String> inboxRes = send("GET", "/api/v1/notifications?unreadOnly=true", userAToken, null);
        assertThat(inboxRes.statusCode()).isEqualTo(200);
        JsonNode inboxJson = objectMapper.readTree(inboxRes.body());
        assertThat(inboxJson.get("totalElements").asLong()).isEqualTo(1);
        assertThat(inboxJson.get("content").get(0).get("read").asBoolean()).isFalse();

        HttpResponse<String> countRes = send("GET", "/api/v1/notifications/unread-count", userAToken, null);
        assertThat(countRes.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(countRes.body()).get("unreadCount").asLong()).isEqualTo(1);

        // IDOR protection: User B cannot mark User A's notification read
        assertThat(send("PATCH", "/api/v1/notifications/" + inAppId + "/read", userBToken, "").statusCode())
                .isEqualTo(403);

        // User A marks read
        HttpResponse<String> readRes = send("PATCH", "/api/v1/notifications/" + inAppId + "/read", userAToken, "");
        assertThat(readRes.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(readRes.body()).get("read").asBoolean()).isTrue();
        assertThat(objectMapper.readTree(
                send("GET", "/api/v1/notifications/unread-count", userAToken, null).body())
                .get("unreadCount").asLong()).isZero();

        // User A updates preferences: disable marketing & email
        HttpResponse<String> prefGet = send("GET", "/api/v1/notifications/preferences", userAToken, null);
        assertThat(prefGet.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(prefGet.body()).get("marketingEnabled").asBoolean()).isFalse();

        String updatePrefBody = """
                {
                  "inAppEnabled": true,
                  "emailEnabled": false,
                  "orderUpdatesEnabled": true,
                  "paymentUpdatesEnabled": true,
                  "marketingEnabled": false,
                  "overrideEmail": "custom-a@commerceadda.dev"
                }
                """;
        HttpResponse<String> prefPut = send("PUT", "/api/v1/notifications/preferences", userAToken, updatePrefBody);
        assertThat(prefPut.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(prefPut.body()).get("emailEnabled").asBoolean()).isFalse();

        // Opted-out MARKETING notification is recorded SKIPPED and excluded from user inbox
        String marketingBody = """
                {
                  "userId": "%s",
                  "category": "MARKETING",
                  "template": "PROMO_WINTER",
                  "title": "Winter Sale",
                  "message": "20 percent off today.",
                  "recipientEmail": "usera@commerceadda.dev"
                }
                """.formatted(userA);
        HttpResponse<String> marketingRes = send("POST", "/api/v1/admin/notifications/send", adminToken, marketingBody);
        assertThat(marketingRes.statusCode()).isEqualTo(202);
        JsonNode marketingNodes = objectMapper.readTree(marketingRes.body());
        assertThat(marketingNodes.get(0).get("status").asText()).isEqualTo("SKIPPED");
        assertThat(objectMapper.readTree(
                send("GET", "/api/v1/notifications", userAToken, null).body())
                .get("totalElements").asLong()).isEqualTo(1);

        // Mark-all read clears new order notifications
        send("POST", "/api/v1/admin/notifications/send", adminToken, orderTriggerBody);
        HttpResponse<String> readAllRes = send("PATCH", "/api/v1/notifications/read-all", userAToken, "");
        assertThat(readAllRes.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(readAllRes.body()).get("updatedCount").asInt()).isEqualTo(1);

        // Admin audit query filters cleanly
        HttpResponse<String> adminListRes = send(
                "GET",
                "/api/v1/admin/notifications?userId=" + userA + "&channel=IN_APP&status=SKIPPED",
                adminToken,
                null
        );
        assertThat(adminListRes.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(adminListRes.body()).get("totalElements").asLong()).isEqualTo(1);
    }

    private HttpResponse<String> send(String method, String path, String bearerToken, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        HttpRequest.BodyPublisher publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body);
        builder.method(method, publisher);
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String signToken(UUID userId, String email, List<String> roles) {
        return Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("roles", roles)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}

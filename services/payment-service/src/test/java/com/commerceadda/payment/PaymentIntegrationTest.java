package com.commerceadda.payment;

import com.commerceadda.payment.security.HmacSignatureVerifier;
import com.commerceadda.payment.service.PaymentService;
import com.commerceadda.payment.web.CorrelationIdFilter;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class PaymentIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private HmacSignatureVerifier signatureVerifier;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void enforcesRbacIdempotencyIdorAndRefundLifecycle() throws Exception {
        UUID buyerA = UUID.randomUUID();
        UUID buyerB = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String systemToken = signToken(UUID.randomUUID(), "order@commerceadda.internal", List.of("SYSTEM"));
        String buyerAToken = signToken(buyerA, "buyera@commerceadda.dev", List.of("CUSTOMER"));
        String buyerBToken = signToken(buyerB, "buyerb@commerceadda.dev", List.of("CUSTOMER"));
        String sellerToken = signToken(UUID.randomUUID(), "seller@commerceadda.dev", List.of("SELLER"));

        String intentBody = """
                {
                  "orderId": "%s",
                  "userId": "%s",
                  "amount": 1499.00,
                  "currency": "INR",
                  "paymentMethod": "CARD"
                }
                """.formatted(orderId, buyerA);

        // RBAC & header checks
        assertThat(send("POST", "/api/v1/payments/intents", null, null, null, intentBody).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/api/v1/payments/intents", sellerToken, "k1", null, intentBody).statusCode()).isEqualTo(403);
        assertThat(send("POST", "/api/v1/payments/intents", systemToken, null, null, intentBody).statusCode()).isEqualTo(400);

        // Create payment intent cleanly
        String idempKey = "pay-idemp-" + orderId;
        HttpResponse<String> created = send("POST", "/api/v1/payments/intents", systemToken, idempKey, null, intentBody);
        assertThat(created.statusCode()).isEqualTo(200);
        JsonNode payment = objectMapper.readTree(created.body());
        UUID paymentId = UUID.fromString(payment.get("paymentId").asText());
        assertThat(payment.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(payment.get("attempts")).hasSize(1);

        // Idempotent replay with same key & payload returns SAME paymentId without extra attempt
        HttpResponse<String> replay = send("POST", "/api/v1/payments/intents", systemToken, idempKey, null, intentBody);
        assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(replay.body()).get("paymentId").asText()).isEqualTo(paymentId.toString());
        assertThat(objectMapper.readTree(replay.body()).get("attempts")).hasSize(1);

        // Reuse Idempotency-Key with altered amount -> 409 Conflict
        String mismatchedBody = """
                {
                  "orderId": "%s",
                  "userId": "%s",
                  "amount": 999.00,
                  "currency": "INR",
                  "paymentMethod": "CARD"
                }
                """.formatted(orderId, buyerA);
        assertThat(send("POST", "/api/v1/payments/intents", systemToken, idempKey, null, mismatchedBody).statusCode())
                .isEqualTo(409);

        // Owner CUSTOMER can read payment; unrelated CUSTOMER gets 403
        assertThat(send("GET", "/api/v1/payments/orders/" + orderId, buyerAToken, null, null, null).statusCode())
                .isEqualTo(200);
        assertThat(send("GET", "/api/v1/payments/orders/" + orderId, buyerBToken, null, null, null).statusCode())
                .isEqualTo(403);

        // CUSTOMER cannot trigger refund; SYSTEM refunds cleanly (SUCCEEDED -> REFUNDED)
        assertThat(send("POST", "/api/v1/payments/" + paymentId + "/refund", buyerAToken, null, null, "{}").statusCode())
                .isEqualTo(403);
        HttpResponse<String> refunded = send("POST", "/api/v1/payments/" + paymentId + "/refund", systemToken, null, null,
                """
                {"reason":"Order cancelled post-capture"}
                """);
        assertThat(refunded.statusCode()).isEqualTo(200);
        JsonNode refundJson = objectMapper.readTree(refunded.body());
        assertThat(refundJson.get("status").asText()).isEqualTo("REFUNDED");
        assertThat(refundJson.get("refundReference").asText()).startsWith("sim_ref_");
        assertThat(refundJson.get("attempts")).hasSize(2);
    }

    @Test
    void unknownPaymentReconcilesViaSchedulerAndAdminAndHandlesSignedWebhooksWithReplayProtection() throws Exception {
        UUID buyerId = UUID.randomUUID();
        UUID schedOrderId = UUID.randomUUID();
        UUID webhookOrderId = UUID.randomUUID();
        String systemToken = signToken(UUID.randomUUID(), "order@commerceadda.internal", List.of("SYSTEM"));
        String opsToken = signToken(UUID.randomUUID(), "ops@commerceadda.dev", List.of("OPERATIONS"));

        // 1. UNKNOWN_THEN_SUCCEED returns 202 UNKNOWN, then scheduler reconciles to SUCCEEDED
        String schedBody = """
                {
                  "orderId": "%s",
                  "userId": "%s",
                  "amount": 750.00,
                  "currency": "INR",
                  "paymentMethod": "UPI",
                  "simulatedOutcome": "UNKNOWN_THEN_SUCCEED"
                }
                """.formatted(schedOrderId, buyerId);
        HttpResponse<String> pendingRes = send(
                "POST", "/api/v1/payments/intents", systemToken, "key-" + schedOrderId, null, schedBody);
        assertThat(pendingRes.statusCode()).isEqualTo(202);
        UUID schedPaymentId = UUID.fromString(objectMapper.readTree(pendingRes.body()).get("paymentId").asText());
        assertThat(objectMapper.readTree(pendingRes.body()).get("status").asText()).isEqualTo("UNKNOWN");

        int dueCount = paymentService.reconcileDuePayments(Instant.now().plusSeconds(60));
        assertThat(dueCount).isEqualTo(1);

        HttpResponse<String> afterReconcile = send(
                "GET", "/api/v1/admin/payments/" + schedPaymentId, opsToken, null, null, null);
        assertThat(afterReconcile.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(afterReconcile.body()).get("status").asText()).isEqualTo("SUCCEEDED");

        // 2. UNKNOWN payment updated via HMAC-SHA256 webhook, replay ignored idempotently, conflicting transition rejected
        String webhookIntentBody = """
                {
                  "orderId": "%s",
                  "userId": "%s",
                  "amount": 2100.00,
                  "currency": "INR",
                  "paymentMethod": "NET_BANKING",
                  "simulatedOutcome": "UNKNOWN"
                }
                """.formatted(webhookOrderId, buyerId);
        HttpResponse<String> unknownRes = send(
                "POST", "/api/v1/payments/intents", systemToken, "key-" + webhookOrderId, null, webhookIntentBody);
        assertThat(unknownRes.statusCode()).isEqualTo(202);
        UUID webhookPaymentId = UUID.fromString(objectMapper.readTree(unknownRes.body()).get("paymentId").asText());

        String webhookPayload = """
                {
                  "providerEventId": "evt_capture_%s",
                  "eventType": "payment.succeeded",
                  "orderId": "%s"
                }
                """.formatted(webhookOrderId.toString().substring(0, 8), webhookOrderId);

        // Missing or wrong signature -> 401
        assertThat(send("POST", "/api/v1/webhooks/payments", null, null, "invalid-sig", webhookPayload).statusCode())
                .isEqualTo(401);

        // Valid HMAC signature -> 200 PROCESSED
        String validSig = "sha256=" + signatureVerifier.signHex(webhookPayload);
        HttpResponse<String> webhookOk = send(
                "POST", "/api/v1/webhooks/payments", null, null, validSig, webhookPayload);
        assertThat(webhookOk.statusCode()).isEqualTo(200);
        JsonNode ack = objectMapper.readTree(webhookOk.body());
        assertThat(ack.get("webhookStatus").asText()).isEqualTo("PROCESSED");
        assertThat(ack.get("paymentStatus").asText()).isEqualTo("SUCCEEDED");

        // Exact replay -> 200 IGNORED_DUPLICATE
        HttpResponse<String> replayWebhook = send(
                "POST", "/api/v1/webhooks/payments", null, null, validSig, webhookPayload);
        assertThat(replayWebhook.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(replayWebhook.body()).get("webhookStatus").asText())
                .isEqualTo("IGNORED_DUPLICATE");

        // Conflicting event after SUCCEEDED -> 409 Conflict
        String failPayload = """
                {
                  "providerEventId": "evt_fail_%s",
                  "eventType": "payment.failed",
                  "orderId": "%s",
                  "failureReason": "Late decline"
                }
                """.formatted(webhookOrderId.toString().substring(0, 8), webhookOrderId);
        String failSig = signatureVerifier.signHex(failPayload);
        assertThat(send("POST", "/api/v1/webhooks/payments", null, null, failSig, failPayload).statusCode())
                .isEqualTo(409);

        Integer outboxSuccess = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'payment.succeeded'",
                Integer.class,
                webhookPaymentId
        );
        assertThat(outboxSuccess).isEqualTo(1);
    }

    private HttpResponse<String> send(
            String method,
            String path,
            String bearerToken,
            String idempotencyKey,
            String webhookSig,
            String jsonBody
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER, "pay-corr-" + UUID.randomUUID());
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        if (webhookSig != null) {
            builder.header("X-Webhook-Signature", webhookSig);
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
}

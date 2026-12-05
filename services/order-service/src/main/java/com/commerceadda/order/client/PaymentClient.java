package com.commerceadda.order.client;

import com.commerceadda.order.security.JwtService;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class PaymentClient {

    private final RestClient paymentRestClient;
    private final JwtService jwtService;

    public PaymentClient(
            @Qualifier("paymentRestClient") RestClient paymentRestClient,
            JwtService jwtService
    ) {
        this.paymentRestClient = paymentRestClient;
        this.jwtService = jwtService;
    }

    public PaymentResult processPayment(PaymentIntentRequest request) {
        String systemToken = jwtService.createInternalSystemToken(request.orderId());
        try {
            ResponseEntity<PaymentIntentResponse> response = paymentRestClient.post()
                    .uri("/api/v1/payments/intents")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + systemToken)
                    .header("Idempotency-Key", request.orderId().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toEntity(PaymentIntentResponse.class);

            HttpStatusCode statusCode = response.getStatusCode();
            PaymentIntentResponse body = response.getBody();
            if (statusCode.value() == 202 || body == null) {
                return new PaymentResult(PaymentOutcomeStatus.UNKNOWN,
                        body != null ? body.providerReference() : null,
                        "Payment processing uncertain; reconciliation required");
            }
            return mapBody(body);
        } catch (HttpClientErrorException ex) {
            return new PaymentResult(PaymentOutcomeStatus.FAILED, null,
                    "Payment declined (" + ex.getStatusCode().value() + ")");
        } catch (RestClientException ex) {
            // Gateway timeout / 5xx / read timeout / network failure leaves payment in UNKNOWN state safely.
            return new PaymentResult(PaymentOutcomeStatus.UNKNOWN, null,
                    "Payment timeout or upstream failure: " + ex.getMessage());
        }
    }

    public PaymentResult getPaymentStatusByOrderId(UUID orderId) {
        String systemToken = jwtService.createInternalSystemToken(orderId);
        try {
            PaymentIntentResponse body = paymentRestClient.get()
                    .uri("/api/v1/payments/orders/{orderId}", orderId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + systemToken)
                    .retrieve()
                    .body(PaymentIntentResponse.class);
            if (body == null) {
                return new PaymentResult(PaymentOutcomeStatus.UNKNOWN, null, "Empty reconciliation response");
            }
            return mapBody(body);
        } catch (HttpClientErrorException.NotFound ex) {
            return new PaymentResult(PaymentOutcomeStatus.FAILED, null,
                    "Payment intent not recorded by provider; safe to compensate");
        } catch (RestClientException ex) {
            return new PaymentResult(PaymentOutcomeStatus.UNKNOWN, null,
                    "Reconciliation call failed: " + ex.getMessage());
        }
    }

    private PaymentResult mapBody(PaymentIntentResponse body) {
        String raw = body.status() != null ? body.status().trim().toUpperCase() : "UNKNOWN";
        return switch (raw) {
            case "SUCCEEDED" -> new PaymentResult(PaymentOutcomeStatus.SUCCEEDED,
                    body.providerReference(), "Payment captured");
            case "FAILED" -> new PaymentResult(PaymentOutcomeStatus.FAILED,
                    body.providerReference(),
                    body.failureReason() != null ? body.failureReason() : "Payment failed");
            default -> new PaymentResult(PaymentOutcomeStatus.UNKNOWN,
                    body.providerReference(), "Payment outcome pending reconciliation (" + raw + ")");
        };
    }

    public enum PaymentOutcomeStatus {
        SUCCEEDED,
        FAILED,
        UNKNOWN
    }

    public record PaymentIntentRequest(
            UUID orderId,
            UUID userId,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            String simulatedOutcome
    ) {
    }

    public record PaymentIntentResponse(
            UUID paymentId,
            UUID orderId,
            String status,
            String providerReference,
            String failureReason
    ) {
    }

    public record PaymentResult(
            PaymentOutcomeStatus status,
            String providerReference,
            String reason
    ) {
    }
}

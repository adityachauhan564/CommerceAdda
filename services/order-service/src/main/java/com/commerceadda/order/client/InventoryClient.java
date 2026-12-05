package com.commerceadda.order.client;

import com.commerceadda.order.security.JwtService;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class InventoryClient {

    private static final String CB_INSTANCE = "inventoryService";

    private final RestClient inventoryRestClient;
    private final JwtService jwtService;
    private final ResilientClientExecutor resilientExecutor;

    @Autowired
    public InventoryClient(
            @Qualifier("inventoryRestClient") RestClient inventoryRestClient,
            JwtService jwtService,
            ResilientClientExecutor resilientExecutor
    ) {
        this.inventoryRestClient = inventoryRestClient;
        this.jwtService = jwtService;
        this.resilientExecutor = resilientExecutor;
    }

    public InventoryClient(RestClient inventoryRestClient, JwtService jwtService) {
        this(inventoryRestClient, jwtService, new ResilientClientExecutor());
    }

    public ReservationResult reserveStock(UUID orderId, List<ReservationLine> lines) {
        String systemToken = jwtService.createInternalSystemToken(orderId);
        try {
            resilientExecutor.executeCircuitBroken(CB_INSTANCE, () ->
                    inventoryRestClient.post()
                            .uri("/api/v1/inventory/reservations")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + systemToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(new ReserveRequest(orderId, lines))
                            .retrieve()
                            .toBodilessEntity());
            return new ReservationResult(ReserveOutcome.RESERVED, "Inventory reserved");
        } catch (HttpClientErrorException ex) {
            return new ReservationResult(ReserveOutcome.REJECTED,
                    "Inventory reservation rejected (" + ex.getStatusCode().value() + ")");
        } catch (CallNotPermittedException | RestClientException ex) {
            return new ReservationResult(ReserveOutcome.UNAVAILABLE,
                    "Inventory service unreachable: " + ex.getMessage());
        }
    }

    public StepAck confirmReservations(UUID orderId) {
        String systemToken = jwtService.createInternalSystemToken(orderId);
        try {
            resilientExecutor.executeCircuitBroken(CB_INSTANCE, () ->
                    inventoryRestClient.post()
                            .uri("/api/v1/inventory/reservations/{orderId}/confirm", orderId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + systemToken)
                            .retrieve()
                            .toBodilessEntity());
            return StepAck.DONE;
        } catch (HttpClientErrorException.Conflict | HttpClientErrorException.NotFound ex) {
            return StepAck.CONFLICT;
        } catch (CallNotPermittedException | RestClientException ex) {
            return StepAck.TRANSIENT_ERROR;
        }
    }

    public StepAck releaseReservations(UUID orderId, String reason) {
        String systemToken = jwtService.createInternalSystemToken(orderId);
        try {
            resilientExecutor.executeCircuitBroken(CB_INSTANCE, () ->
                    inventoryRestClient.post()
                            .uri("/api/v1/inventory/reservations/{orderId}/release", orderId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + systemToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(new ReleaseRequest(reason))
                            .retrieve()
                            .toBodilessEntity());
            return StepAck.DONE;
        } catch (HttpClientErrorException.NotFound ex) {
            // No reservation rows exist to release.
            return StepAck.DONE;
        } catch (HttpClientErrorException.Conflict ex) {
            return StepAck.CONFLICT;
        } catch (CallNotPermittedException | RestClientException ex) {
            return StepAck.TRANSIENT_ERROR;
        }
    }

    public enum ReserveOutcome {
        RESERVED,
        REJECTED,
        UNAVAILABLE
    }

    public enum StepAck {
        DONE,
        CONFLICT,
        TRANSIENT_ERROR
    }

    public record ReservationLine(UUID productId, int quantity) {
    }

    public record ReserveRequest(UUID orderId, List<ReservationLine> items) {
    }

    public record ReleaseRequest(String reason) {
    }

    public record ReservationResult(ReserveOutcome outcome, String detail) {
    }
}

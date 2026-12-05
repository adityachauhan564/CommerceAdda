package com.commerceadda.payment.web;

import com.commerceadda.payment.domain.PaymentStatus;
import com.commerceadda.payment.security.AuthenticatedUser;
import com.commerceadda.payment.service.PaymentService;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentIntentRequest;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentResponse;
import com.commerceadda.payment.web.dto.PaymentDtos.RefundRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/intents")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM', 'CUSTOMER')")
    public ResponseEntity<PaymentResponse> createIntent(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PaymentIntentRequest request
    ) {
        PaymentResponse response = paymentService.createAndProcessIntent(user, idempotencyKey, request);
        HttpStatus status = response.status() == PaymentStatus.UNKNOWN ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/orders/{orderId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM', 'CUSTOMER')")
    public PaymentResponse getByOrderId(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return paymentService.getByOrderId(user, orderId);
    }

    @PostMapping("/{paymentId}/refund")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM')")
    public PaymentResponse refundPayment(
            @PathVariable UUID paymentId,
            @Valid @RequestBody(required = false) RefundRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        return paymentService.refundPayment(paymentId, reason);
    }
}

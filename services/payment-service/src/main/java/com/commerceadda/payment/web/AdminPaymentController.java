package com.commerceadda.payment.web;

import com.commerceadda.payment.domain.PaymentStatus;
import com.commerceadda.payment.service.PaymentService;
import com.commerceadda.payment.web.dto.PaymentDtos.PaymentResponse;
import com.commerceadda.payment.web.dto.PaymentDtos.ReconcilePaymentRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/payments")
@PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS')")
public class AdminPaymentController {

    private final PaymentService paymentService;

    public AdminPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    public Page<PaymentResponse> listPayments(
            @RequestParam(required = false) PaymentStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return paymentService.listAdminPayments(status, pageable);
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse getPaymentDetail(@PathVariable UUID paymentId) {
        return paymentService.getAdminPayment(paymentId);
    }

    @PostMapping("/{paymentId}/reconcile")
    public PaymentResponse reconcilePayment(
            @PathVariable UUID paymentId,
            @Valid @RequestBody(required = false) ReconcilePaymentRequest request
    ) {
        PaymentStatus outcome = request != null ? request.resolvedOutcome() : null;
        String reason = request != null ? request.reason() : null;
        return paymentService.reconcilePayment(paymentId, outcome, reason);
    }
}

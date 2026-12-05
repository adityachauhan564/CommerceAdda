package com.commerceadda.payment.service;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliationScheduler.class);

    private final PaymentService paymentService;

    public PaymentReconciliationScheduler(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Scheduled(fixedDelayString = "${app.payment.reconciliation-interval-ms:30000}")
    public void reconcilePendingPayments() {
        int reconciled = paymentService.reconcileDuePayments(Instant.now());
        if (reconciled > 0) {
            log.info("Reconciled {} pending UNKNOWN payment(s)", reconciled);
        }
    }
}

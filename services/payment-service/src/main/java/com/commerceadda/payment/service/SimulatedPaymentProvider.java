package com.commerceadda.payment.service;

import com.commerceadda.payment.domain.PaymentEntity;
import com.commerceadda.payment.domain.PaymentStatus;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class SimulatedPaymentProvider {

    public ProviderChargeResult charge(
            UUID orderId,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            String simulatedOutcome
    ) {
        String ref = "sim_pay_" + UUID.randomUUID().toString().substring(0, 12);
        String directive = simulatedOutcome != null ? simulatedOutcome.trim().toUpperCase(Locale.ROOT) : "SUCCEEDED";

        return switch (directive) {
            case "FAILED" -> new ProviderChargeResult(
                    PaymentStatus.FAILED,
                    ref,
                    "CARD_DECLINED",
                    "Simulated issuer declined payment"
            );
            case "UNKNOWN", "TIMEOUT", "UNKNOWN_THEN_SUCCEED", "UNKNOWN_THEN_FAIL" -> new ProviderChargeResult(
                    PaymentStatus.UNKNOWN,
                    ref,
                    "GATEWAY_TIMEOUT",
                    "Simulated gateway timeout; outcome pending reconciliation"
            );
            default -> new ProviderChargeResult(
                    PaymentStatus.SUCCEEDED,
                    ref,
                    "CAPTURED",
                    "Simulated payment captured cleanly"
            );
        };
    }

    public ProviderChargeResult queryStatus(PaymentEntity payment) {
        String directive = payment.getSimulatedOutcome() != null
                ? payment.getSimulatedOutcome().trim().toUpperCase(Locale.ROOT)
                : "";
        return switch (directive) {
            case "UNKNOWN_THEN_SUCCEED" -> new ProviderChargeResult(
                    PaymentStatus.SUCCEEDED,
                    payment.getProviderReference(),
                    "RECONCILED_CAPTURED",
                    "Provider confirmed asynchronous capture during reconciliation"
            );
            case "UNKNOWN_THEN_FAIL" -> new ProviderChargeResult(
                    PaymentStatus.FAILED,
                    payment.getProviderReference(),
                    "RECONCILED_DECLINED",
                    "Provider confirmed failure during reconciliation"
            );
            default -> new ProviderChargeResult(
                    PaymentStatus.UNKNOWN,
                    payment.getProviderReference(),
                    "STILL_PENDING",
                    "Provider settlement still pending"
            );
        };
    }

    public String issueRefund(PaymentEntity payment, String reason) {
        return "sim_ref_" + UUID.randomUUID().toString().substring(0, 12);
    }

    public record ProviderChargeResult(
            PaymentStatus status,
            String providerReference,
            String responseCode,
            String message
    ) {
    }
}

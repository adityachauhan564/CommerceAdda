package com.commerceadda.payment.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class PaymentOutboxRelayScheduler {

    private final PaymentOutboxRelayService relayService;

    public PaymentOutboxRelayScheduler(PaymentOutboxRelayService relayService) {
        this.relayService = relayService;
    }

    @Scheduled(fixedDelayString = "${app.kafka.outbox-poll-interval-ms:1000}")
    public void pollAndPublish() {
        relayService.publishPendingBatch();
    }
}

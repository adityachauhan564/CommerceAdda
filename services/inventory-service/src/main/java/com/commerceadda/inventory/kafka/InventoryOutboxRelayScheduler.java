package com.commerceadda.inventory.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class InventoryOutboxRelayScheduler {

    private final InventoryOutboxRelayService relayService;

    public InventoryOutboxRelayScheduler(InventoryOutboxRelayService relayService) {
        this.relayService = relayService;
    }

    @Scheduled(fixedDelayString = "${app.kafka.outbox-poll-interval-ms:1000}")
    public void pollAndPublish() {
        relayService.publishPendingBatch();
    }
}

package com.commerceadda.order.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Instant;

@Component
public class SagaRecoveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(SagaRecoveryScheduler.class);

    private final OrderSagaOrchestrator orchestrator;

    public SagaRecoveryScheduler(OrderSagaOrchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @Scheduled(fixedDelayString = "${app.order.saga-recovery-interval-ms:30000}")
    public void runRecoveryPass() {
        int processed = orchestrator.recoverDueSagas(Instant.now());
        if (processed > 0) {
            log.info("Recovered or reconciled {} waiting order saga(s)", processed);
        }
    }
}

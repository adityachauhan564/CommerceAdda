package com.commerceadda.inventory.service;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryScheduler.class);

    private final InventoryReservationService reservationService;

    public ReservationExpiryScheduler(InventoryReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @Scheduled(fixedDelayString = "${app.inventory.expiry-interval-ms:30000}")
    public void releaseExpiredReservations() {
        int released = reservationService.expireStaleReservations(Instant.now());
        if (released > 0) {
            log.info("Expired and released {} stale inventory reservations", released);
        }
    }
}

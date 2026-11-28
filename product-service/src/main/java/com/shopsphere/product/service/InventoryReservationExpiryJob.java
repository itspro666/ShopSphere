package com.shopsphere.product.service;

import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.product.domain.InventoryReservation;
import com.shopsphere.product.repo.InventoryReservationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * Marks expired reservations as awaiting an order-service decision. It deliberately
 * does not release stock itself: Order Service must first decide whether the order
 * was paid/confirmed or should be cancelled. This prevents an expiry/payment race.
 */
@Component
public class InventoryReservationExpiryJob {
    private final InventoryReservationRepository reservations;
    private final OutboxService outbox;

    public InventoryReservationExpiryJob(InventoryReservationRepository reservations, OutboxService outbox) {
        this.reservations = reservations;
        this.outbox = outbox;
    }

    @Scheduled(fixedDelayString = "${app.inventory.expiry-poll-ms:30000}")
    @Transactional
    public void markExpiredReservations() {
        var expired = reservations.findExpiredReservations(Instant.now(), PageRequest.of(0, 50));
        for (InventoryReservation reservation : expired) {
            reservation.markExpiryPending();
            outbox.publishLater(KafkaTopics.INVENTORY_EVENTS, "InventoryReservationExpired",
                    reservation.getOrderId(), Map.of(
                            "orderId", reservation.getOrderId(),
                            "expiredAt", Instant.now().toString()
                    ));
        }
    }
}

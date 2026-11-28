package com.shopsphere.product.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InventoryReservationLifecycleTest {
    @Test
    void expiryMovesReservationToPendingDecisionWithoutReleasingIt() {
        InventoryReservation reservation = new InventoryReservation("order-1", Instant.now().plusSeconds(300));
        reservation.markExpiryPending();
        assertEquals(InventoryReservation.EXPIRY_PENDING, reservation.getStatus());
    }

    @Test
    void paymentConfirmationCanWinExpiryRace() {
        InventoryReservation reservation = new InventoryReservation("order-2", Instant.now().plusSeconds(300));
        reservation.markExpiryPending();
        reservation.confirm();
        assertEquals(InventoryReservation.CONFIRMED, reservation.getStatus());
    }

    @Test
    void cancellationCanReleaseAnExpiryPendingReservationExactlyOnce() {
        InventoryReservation reservation = new InventoryReservation("order-3", Instant.now().plusSeconds(300));
        reservation.markExpiryPending();
        reservation.release();
        reservation.release();
        assertEquals(InventoryReservation.RELEASED, reservation.getStatus());
    }

    @Test
    void confirmedReservationCannotBeReleasedByLateCancellation() {
        InventoryReservation reservation = new InventoryReservation("order-4", Instant.now().plusSeconds(300));
        reservation.confirm();
        reservation.release();
        assertEquals(InventoryReservation.CONFIRMED, reservation.getStatus());
    }
}

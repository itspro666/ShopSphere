package com.shopsphere.payment.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NotificationOutboxMessageTest {

    @Test
    void retriesUseBackoffAndEventuallyBecomeDeadLetter() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        for (int attempt = 1; attempt <= 7; attempt++) {
            message.claim();
            message.markFailed("MailException");
            assertEquals("RETRY", message.getStatus());
            assertNotNull(message.getNextAttemptAt());
        }

        message.claim();
        message.markFailed("MailException");
        assertEquals("DEAD", message.getStatus());
        assertEquals(8, message.getAttempts());
        assertEquals("MailException", message.getLastErrorCode());
    }

    @Test
    void expiredWorkerCannotOverwriteTheResultOfANewerClaim() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        message.claim(); // worker A
        message.claim(); // worker B reclaims after worker A's lease expires

        assertFalse(message.markSent(1), "worker A must not finalize worker B's claim");
        assertFalse(message.markFailed("LateFailure", 1),
                "worker A must not overwrite worker B's result with a stale failure");
        assertEquals("SENDING", message.getStatus());
        assertEquals(2, message.getAttempts());

        assertTrue(message.markSent(2));
        assertEquals("SENT", message.getStatus());
    }

    @Test
    void successfulDeliveryIsTerminal() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        message.claim();
        message.markSent();

        assertEquals("SENT", message.getStatus());
        assertNotNull(message.getSentAt());
        assertNull(message.getLastErrorCode());
    }
}

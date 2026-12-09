package com.shopsphere.payment.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NotificationOutboxMessageTest {

    @Test
    void retriesUseBackoffAndEventuallyBecomeDeadLetter() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        for (int attempt = 1; attempt <= 7; attempt++) {
            String token = message.claim();
            assertTrue(message.markFailed(token, "MailException"));
            assertEquals("RETRY", message.getStatus());
            assertNotNull(message.getNextAttemptAt());
        }

        String finalToken = message.claim();
        assertTrue(message.markFailed(finalToken, "MailException"));
        assertEquals("DEAD", message.getStatus());
        assertEquals(8, message.getAttempts());
        assertEquals("MailException", message.getLastErrorCode());
    }

    @Test
    void successfulDeliveryIsTerminal() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        String token = message.claim();
        assertTrue(message.markSent(token));

        assertEquals("SENT", message.getStatus());
        assertNotNull(message.getSentAt());
        assertNull(message.getLastErrorCode());
    }

    @Test
    void deadLetterReplayResetsAttemptStateAndErrorMetadata() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        for (int attempt = 0; attempt < 8; attempt++) {
            String token = message.claim();
            assertTrue(message.markFailed(token, "MailException"));
        }
        assertEquals("DEAD", message.getStatus());
        assertEquals(8, message.getAttempts());
        assertEquals("MailException", message.getLastErrorCode());

        message.requeueDead();

        assertEquals("PENDING", message.getStatus());
        assertEquals(0, message.getAttempts());
        assertNull(message.getLastErrorCode());
        assertNotNull(message.getNextAttemptAt());
    }

    @Test
    void replayRejectsNotificationsThatAreNotDeadLettered() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        assertThrows(IllegalStateException.class, message::requeueDead);
    }

    @Test
    void staleClaimCannotCompleteOrFailANewerAttempt() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        String expiredClaim = message.claim();
        String currentClaim = message.claim();

        assertNotEquals(expiredClaim, currentClaim);
        assertFalse(message.markSent(expiredClaim));
        assertFalse(message.markFailed(expiredClaim, "LateMailException"));
        assertEquals("SENDING", message.getStatus());
        assertEquals(currentClaim, message.getClaimToken());

        assertTrue(message.markSent(currentClaim));
        assertEquals("SENT", message.getStatus());
        assertNull(message.getClaimToken());
    }

    @Test
    void staleFailureCannotOverwriteTheCurrentClaim() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        String oldClaim = message.claim();
        String newClaim = message.claim();

        assertFalse(message.markFailed(oldClaim, "LateMailException"));
        assertEquals("SENDING", message.getStatus());
        assertEquals(newClaim, message.getClaimToken());
    }
}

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
    void successfulDeliveryIsTerminal() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        message.claim();
        message.markSent();

        assertEquals("SENT", message.getStatus());
        assertNotNull(message.getSentAt());
        assertNull(message.getLastErrorCode());
    }

    @Test
    void deadLetterReplayResetsAttemptStateAndErrorMetadata() {
        NotificationOutboxMessage message =
                new NotificationOutboxMessage("customer@example.com", "Order confirmed", "Order details");

        for (int attempt = 0; attempt < 8; attempt++) {
            message.claim();
            message.markFailed("MailException");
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
}

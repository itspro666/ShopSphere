package com.shopsphere.common.outbox;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class OutboxEventTest {

    @Test
    void newEventStartsWithZeroAttemptsAndNoDeadLetterTimestamp() {
        OutboxEvent event = new OutboxEvent("event-1", "orders", "order-1", "{}");

        assertEquals("event-1", event.getId());
        assertEquals(0, event.getAttempts());
        assertNull(event.getDeadLetteredAt());
        assertNotNull(event.getCreatedAt());
    }

    @Test
    void replayRejectsAnEventThatIsNotDeadLettered() {
        OutboxEvent event = new OutboxEvent("event-2", "orders", "order-2", "{}");

        assertThrows(IllegalStateException.class, event::requeueDead);
    }

    @Test
    void claimIncrementsAttemptCount() {
        OutboxEvent event = new OutboxEvent("event-3", "orders", "order-3", "{}");

        event.claim("claim-token", Instant.now().plusSeconds(120));

        assertEquals(1, event.getAttempts());
    }
}

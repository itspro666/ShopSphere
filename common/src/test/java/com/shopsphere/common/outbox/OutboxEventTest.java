package com.shopsphere.common.outbox;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class OutboxEventTest {

    @Test
    void newEventStartsImmediatelyEligibleAndUnclaimed() {
        Instant before = Instant.now();
        OutboxEvent event = new OutboxEvent("event-1", "orders", "order-1", "{\"eventId\":\"event-1\"}");

        assertEquals("event-1", event.getId());
        assertEquals(0, event.getAttempts());
        assertNull(event.getDeadLetteredAt());
        assertTrue(!event.getCreatedAt().isBefore(before));
    }

    @Test
    void deadLetterReplayResetsRetryStateAndCanBeClaimedAgain() {
        OutboxEvent event = new OutboxEvent("event-2", "orders", "order-2", "{}");
        event.claim("claim-1", Instant.now().plusSeconds(120));
        event.requeueDead();

        assertEquals(0, event.getAttempts());
        assertNull(event.getDeadLetteredAt());
        assertNull(event.getLastErrorCode());
    }

    @Test
    void replayRejectsAnEventThatIsNotDeadLettered() {
        OutboxEvent event = new OutboxEvent("event-3", "orders", "order-3", "{}");

        assertThrows(IllegalStateException.class, event::requeueDead);
    }
}

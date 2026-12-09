package com.shopsphere.common.outbox;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxAdminServiceTest {

    @Test
    void replayRejectsEventWhenEarlierAggregateEventIsUnpublished() throws Exception {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        OutboxEvent event = deadEvent("event-2", Instant.parse("2026-12-07T12:00:02Z"));
        when(repository.findLockedById("event-2")).thenReturn(Optional.of(event));
        when(repository.existsUnpublishedPredecessor("payments", "order-1",
                event.getCreatedAt(), event.getId())).thenReturn(true);

        OutboxAdminService service = new OutboxAdminService(repository);

        assertThrows(IllegalStateException.class, () -> service.replay("event-2"));
        assertNotNull(event.getDeadLetteredAt());
        verify(repository).existsUnpublishedPredecessor("payments", "order-1",
                event.getCreatedAt(), event.getId());
    }

    @Test
    void replayRequeuesEarliestDeadEventWhenNoPredecessorExists() throws Exception {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        OutboxEvent event = deadEvent("event-1", Instant.parse("2026-12-07T12:00:01Z"));
        when(repository.findLockedById("event-1")).thenReturn(Optional.of(event));
        when(repository.existsUnpublishedPredecessor("payments", "order-1",
                event.getCreatedAt(), event.getId())).thenReturn(false);

        OutboxAdminService service = new OutboxAdminService(repository);
        service.replay("event-1");

        assertNull(event.getDeadLetteredAt());
        assertEquals(0, event.getAttempts());
    }

    private OutboxEvent deadEvent(String id, Instant createdAt) throws Exception {
        OutboxEvent event = new OutboxEvent(id, "payments", "order-1", "{}");
        Field created = OutboxEvent.class.getDeclaredField("createdAt");
        created.setAccessible(true);
        created.set(event, createdAt);
        Field deadLettered = OutboxEvent.class.getDeclaredField("deadLetteredAt");
        deadLettered.setAccessible(true);
        deadLettered.set(event, createdAt.plusSeconds(60));
        Field attempts = OutboxEvent.class.getDeclaredField("attempts");
        attempts.setAccessible(true);
        attempts.setInt(event, 8);
        return event;
    }
}

package com.shopsphere.common.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {

    /**
     * Atomically claims an event ID in the same transaction as its business effects.
     * MySQL's INSERT IGNORE waits for a competing insert on the primary key and returns
     * zero when another transaction has already committed the claim.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO processed_events (event_id, processed_at)
            VALUES (:eventId, CURRENT_TIMESTAMP)
            """, nativeQuery = true)
    int claim(@Param("eventId") String eventId);
}

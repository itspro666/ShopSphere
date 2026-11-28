package com.shopsphere.common.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {
    @Query(value = """
            SELECT * FROM outbox_events
            WHERE published_at IS NULL AND dead_lettered_at IS NULL
              AND attempts < 8 AND next_attempt_at <= :now
              AND (claimed_until IS NULL OR claimed_until <= :now)
            ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockPendingBatch(@Param("now") Instant now);

    @Modifying
    @Query(value = """
            UPDATE outbox_events
            SET dead_lettered_at = :now, claim_token = NULL, claimed_until = NULL,
                last_error_code = COALESCE(last_error_code, 'MAX_ATTEMPTS_EXHAUSTED')
            WHERE published_at IS NULL AND dead_lettered_at IS NULL
              AND attempts >= 8 AND claimed_until IS NOT NULL AND claimed_until <= :now
            """, nativeQuery = true)
    int deadLetterExpiredExhausted(@Param("now") Instant now);

    @Modifying
    @Query(value = """
            UPDATE outbox_events
            SET published_at = :now, claim_token = NULL, claimed_until = NULL,
                last_error_code = NULL
            WHERE id = :id AND claim_token = :claimToken AND published_at IS NULL
            """, nativeQuery = true)
    int markPublished(@Param("id") String id, @Param("claimToken") String claimToken,
                      @Param("now") Instant now);

    @Modifying
    @Query(value = """
            UPDATE outbox_events
            SET dead_lettered_at = CASE WHEN :dead THEN :now ELSE NULL END,
                next_attempt_at = :nextAttemptAt, last_error_code = :errorCode,
                claim_token = NULL, claimed_until = NULL
            WHERE id = :id AND claim_token = :claimToken AND published_at IS NULL
            """, nativeQuery = true)
    int markFailed(@Param("id") String id, @Param("claimToken") String claimToken,
                   @Param("now") Instant now, @Param("nextAttemptAt") Instant nextAttemptAt,
                   @Param("dead") boolean dead, @Param("errorCode") String errorCode);
}

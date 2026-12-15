package com.shopsphere.common.outbox;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {
    @Query(value = """
            SELECT candidate.* FROM outbox_events candidate
            WHERE candidate.published_at IS NULL AND candidate.dead_lettered_at IS NULL
              AND candidate.attempts < 8 AND candidate.next_attempt_at <= :now
              AND (candidate.claimed_until IS NULL OR candidate.claimed_until <= :now)
              AND NOT EXISTS (
                  SELECT 1 FROM outbox_events prior_event
                  WHERE prior_event.topic = candidate.topic
                    AND prior_event.aggregate_key = candidate.aggregate_key
                    AND prior_event.published_at IS NULL
                    AND (
                        prior_event.created_at < candidate.created_at
                        OR (prior_event.created_at = candidate.created_at AND prior_event.id < candidate.id)
                    )
              )
            ORDER BY candidate.created_at, candidate.id
            LIMIT 5 FOR UPDATE SKIP LOCKED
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

    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM outbox_events prior_event
                WHERE prior_event.topic = :topic
                  AND prior_event.aggregate_key = :aggregateKey
                  AND prior_event.published_at IS NULL
                  AND (
                      prior_event.created_at < :createdAt
                      OR (prior_event.created_at = :createdAt AND prior_event.id < :id)
                  )
            )
            """, nativeQuery = true)
    boolean existsUnpublishedPredecessor(@Param("topic") String topic,
                                         @Param("aggregateKey") String aggregateKey,
                                         @Param("createdAt") Instant createdAt,
                                         @Param("id") String id);

    List<OutboxEvent> findTop100ByDeadLetteredAtIsNotNullOrderByDeadLetteredAtAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select event from OutboxEvent event where event.id = :id")
    Optional<OutboxEvent> findLockedById(@Param("id") String id);
}

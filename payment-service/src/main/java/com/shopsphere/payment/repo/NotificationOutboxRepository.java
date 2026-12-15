package com.shopsphere.payment.repo;

import com.shopsphere.payment.domain.NotificationOutboxMessage;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutboxMessage, String> {
    @Query(value = """
            SELECT * FROM notification_outbox
            WHERE status IN ('PENDING', 'RETRY', 'SENDING')
              AND next_attempt_at <= CURRENT_TIMESTAMP(6)
            ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<NotificationOutboxMessage> lockNextDue();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NotificationOutboxMessage n where n.id = :id")
    Optional<NotificationOutboxMessage> findLockedById(@Param("id") String id);

    List<NotificationOutboxMessage> findTop100ByStatusOrderByCreatedAtAsc(String status);
    long deleteByStatusAndSentAtBefore(String status, Instant cutoff);
}

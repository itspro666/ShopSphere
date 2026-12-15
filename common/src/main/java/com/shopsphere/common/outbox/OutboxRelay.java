package com.shopsphere.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int MAX_ATTEMPTS = 8;
    private static final long LEASE_SECONDS = 120;
    private static final long MAX_BACKOFF_SECONDS = 6 * 60 * 60;

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate tx;

    public OutboxRelay(OutboxEventRepository repository, KafkaTemplate<String, String> kafka,
                       TransactionTemplate tx) {
        this.repository = repository;
        this.kafka = kafka;
        this.tx = tx;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:1000}")
    public void relay() {
        try {
            List<ClaimedEvent> batch = tx.execute(status -> {
                Instant now = Instant.now();
                repository.deadLetterExpiredExhausted(now);
                List<OutboxEvent> events = repository.lockPendingBatch(now);
                return events.stream().map(event -> {
                    String token = UUID.randomUUID().toString();
                    event.claim(token, now.plusSeconds(LEASE_SECONDS));
                    return new ClaimedEvent(event.getId(), event.getTopic(), event.getAggregateKey(),
                            event.getPayload(), event.getAttempts(), token);
                }).toList();
            });
            if (batch == null || batch.isEmpty()) return;

            for (ClaimedEvent event : batch) {
                try {
                    kafka.send(event.topic(), event.aggregateKey(), event.payload())
                            .get(8, TimeUnit.SECONDS);
                    tx.executeWithoutResult(status ->
                            repository.markPublished(event.id(), event.claimToken(), Instant.now()));
                } catch (Exception exception) {
                    boolean dead = event.attempts() >= MAX_ATTEMPTS;
                    long delay = backoffSeconds(event.attempts());
                    Instant now = Instant.now();
                    String code = exception.getClass().getSimpleName();
                    if (code.length() > 120) code = code.substring(0, 120);
                    String errorCode = code;
                    tx.executeWithoutResult(status -> repository.markFailed(
                            event.id(), event.claimToken(), now,
                            dead ? now : now.plusSeconds(delay), dead, errorCode));
                    log.warn("Outbox event {} publish failed on attempt {}{}",
                            event.id(), event.attempts(), dead ? "; moved to DEAD" : "");
                }
            }
        } catch (Exception exception) {
            log.error("Outbox relay batch failed", exception);
        }
    }

    private long backoffSeconds(int attempts) {
        int exponent = Math.max(0, Math.min(attempts - 1, 10));
        return Math.min(30L * (1L << exponent), MAX_BACKOFF_SECONDS);
    }

    private record ClaimedEvent(String id, String topic, String aggregateKey, String payload,
                                int attempts, String claimToken) {}
}

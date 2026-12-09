package com.shopsphere.common.outbox;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class OutboxAdminService {
    private final OutboxEventRepository repository;

    public OutboxAdminService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<DeadLetterSummary> deadLetters() {
        return repository.findTop100ByDeadLetteredAtIsNotNullOrderByDeadLetteredAtAsc()
                .stream()
                .map(event -> new DeadLetterSummary(event.getId(), event.getTopic(),
                        event.getAggregateKey(), event.getAttempts(), event.getCreatedAt(),
                        event.getDeadLetteredAt(), event.getLastErrorCode()))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void replay(String id) {
        OutboxEvent event = repository.findLockedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Outbox event not found"));
        if (repository.existsUnpublishedPredecessor(event.getTopic(), event.getAggregateKey(),
                event.getCreatedAt(), event.getId())) {
            throw new IllegalStateException(
                    "An earlier unpublished event for this aggregate must be resolved before replay");
        }
        event.requeueDead();
    }

    public record DeadLetterSummary(String id, String topic, String aggregateKey, int attempts,
                                    Instant createdAt, Instant deadLetteredAt, String lastErrorCode) { }
}

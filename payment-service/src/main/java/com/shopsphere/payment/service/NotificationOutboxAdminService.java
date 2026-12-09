package com.shopsphere.payment.service;

import com.shopsphere.payment.domain.NotificationOutboxMessage;
import com.shopsphere.payment.repo.NotificationOutboxRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationOutboxAdminService {
    private final NotificationOutboxRepository repository;

    public NotificationOutboxAdminService(NotificationOutboxRepository repository) {
        this.repository = repository;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<DeadNotification> deadLetters() {
        return repository.findTop100ByStatusOrderByCreatedAtAsc("DEAD").stream()
                .map(message -> new DeadNotification(message.getId(), message.getStatus(),
                        message.getAttempts(), message.getCreatedAt(), message.getLastErrorCode()))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void replay(String id) {
        NotificationOutboxMessage message = repository.findLockedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Notification outbox item not found"));
        message.requeueDead();
    }

    public record DeadNotification(String id, String status, int attempts,
                                   Instant createdAt, String lastErrorCode) { }
}

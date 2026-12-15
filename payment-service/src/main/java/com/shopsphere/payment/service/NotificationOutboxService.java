package com.shopsphere.payment.service;

import com.shopsphere.payment.domain.NotificationOutboxMessage;
import com.shopsphere.payment.repo.NotificationOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationOutboxService {
    private final NotificationOutboxRepository repository;

    public NotificationOutboxService(NotificationOutboxRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void enqueue(String recipient, String subject, String body) {
        if (recipient == null || recipient.isBlank() || subject == null || subject.isBlank()
                || body == null || body.isBlank()) {
            throw new IllegalArgumentException("Notification recipient, subject, and body are required");
        }
        repository.save(new NotificationOutboxMessage(recipient, subject, body));
    }
}

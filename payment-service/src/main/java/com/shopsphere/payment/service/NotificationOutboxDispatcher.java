package com.shopsphere.payment.service;

import com.shopsphere.payment.domain.NotificationOutboxMessage;
import com.shopsphere.payment.repo.NotificationOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class NotificationOutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxDispatcher.class);
    private final NotificationOutboxRepository repository;
    private final OrderEmailNotifier notifier;
    private final TransactionTemplate transaction;

    public NotificationOutboxDispatcher(NotificationOutboxRepository repository,
                                        OrderEmailNotifier notifier,
                                        PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.notifier = notifier;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.notifications.outbox-poll-ms:2000}")
    public void dispatch() {
        for (int i = 0; i < 20; i++) {
            NotificationOutboxMessage claimed = transaction.execute(status ->
                    repository.lockNextDue().map(message -> {
                        message.claim();
                        return repository.saveAndFlush(message);
                    }).orElse(null));
            if (claimed == null) return;

            try {
                // Network I/O is deliberately outside the database transaction.
                notifier.notify(claimed.getRecipient(), claimed.getSubject(), claimed.getBody());
                transaction.executeWithoutResult(status -> repository.findLockedById(claimed.getId())
                        .ifPresent(message -> message.markSent(claimed.getClaimToken())));
            } catch (Exception ex) {
                String safeCode = ex.getClass().getSimpleName();
                transaction.executeWithoutResult(status -> repository.findLockedById(claimed.getId())
                        .ifPresent(message -> message.markFailed(claimed.getClaimToken(), safeCode)));
                log.warn("Notification delivery failed for outbox item {}; retry state recorded",
                        claimed.getId());
            }
        }
    }
}

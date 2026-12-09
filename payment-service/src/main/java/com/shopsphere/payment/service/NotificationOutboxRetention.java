package com.shopsphere.payment.service;

import com.shopsphere.payment.repo.NotificationOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class NotificationOutboxRetention {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxRetention.class);
    private final NotificationOutboxRepository repository;
    private final long retentionDays;

    public NotificationOutboxRetention(NotificationOutboxRepository repository,
            @Value("${app.notifications.outbox-retention-days:30}") long retentionDays) {
        if (retentionDays < 1) throw new IllegalArgumentException("Notification outbox retention must be at least one day");
        this.repository = repository;
        this.retentionDays = retentionDays;
    }

    @Scheduled(cron = "${app.notifications.outbox-retention-cron:0 30 3 * * *}")
    @Transactional
    public void purgeSentRecords() {
        long deleted = repository.deleteByStatusAndSentAtBefore(
                "SENT", Instant.now().minus(retentionDays, ChronoUnit.DAYS));
        if (deleted > 0) log.info("Purged {} sent notification outbox records past retention", deleted);
    }
}

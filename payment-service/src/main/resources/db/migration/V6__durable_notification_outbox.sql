CREATE TABLE notification_outbox (
    id VARCHAR(36) NOT NULL,
    recipient VARCHAR(190) NOT NULL,
    subject VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    sent_at TIMESTAMP(6) NULL,
    last_error_code VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_notification_outbox_due (status, next_attempt_at, created_at)
);

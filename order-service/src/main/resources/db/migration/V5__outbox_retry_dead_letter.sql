ALTER TABLE outbox_events
    ADD COLUMN next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    ADD COLUMN claimed_until TIMESTAMP(6) NULL,
    ADD COLUMN claim_token VARCHAR(36) NULL,
    ADD COLUMN dead_lettered_at TIMESTAMP(6) NULL,
    ADD COLUMN last_error_code VARCHAR(120) NULL,
    ADD INDEX idx_outbox_retry_claim (published_at, dead_lettered_at, next_attempt_at, claimed_until, created_at),
    ADD INDEX idx_outbox_dead_letter (dead_lettered_at, created_at);

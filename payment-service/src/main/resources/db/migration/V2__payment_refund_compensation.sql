ALTER TABLE payments
    ADD COLUMN refund_status VARCHAR(20) NOT NULL DEFAULT 'NOT_REQUIRED',
    ADD COLUMN refund_provider_id VARCHAR(100) NULL,
    ADD COLUMN refund_idempotency_key VARCHAR(36) NULL,
    ADD UNIQUE KEY uk_payment_refund_idempotency (refund_idempotency_key);

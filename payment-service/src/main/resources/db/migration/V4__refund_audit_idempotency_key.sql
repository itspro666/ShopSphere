ALTER TABLE refund_reconciliation_audit
    ADD COLUMN idempotency_key VARCHAR(36) NULL AFTER resulting_refund_id;

CREATE INDEX idx_refund_audit_idempotency
    ON refund_reconciliation_audit (idempotency_key);

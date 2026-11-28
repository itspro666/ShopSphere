CREATE TABLE refund_reconciliation_audit (
    id VARCHAR(36) NOT NULL,
    payment_id VARCHAR(36) NOT NULL,
    order_id VARCHAR(36) NOT NULL,
    actor_user_id VARCHAR(36) NOT NULL,
    action VARCHAR(30) NOT NULL,
    previous_refund_id VARCHAR(100) NULL,
    resulting_refund_id VARCHAR(100) NULL,
    previous_status VARCHAR(20) NOT NULL,
    resulting_status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_refund_audit_payment_created (payment_id, created_at),
    KEY idx_refund_audit_order_created (order_id, created_at)
);

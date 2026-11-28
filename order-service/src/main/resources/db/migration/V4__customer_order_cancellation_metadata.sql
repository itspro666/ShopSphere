ALTER TABLE orders
    ADD COLUMN cancellation_reason VARCHAR(300) NULL,
    ADD COLUMN cancelled_at TIMESTAMP(6) NULL;

CREATE INDEX idx_order_cancelled_at ON orders(cancelled_at);

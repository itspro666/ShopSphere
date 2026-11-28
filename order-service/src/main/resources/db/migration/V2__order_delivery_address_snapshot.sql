ALTER TABLE orders
    ADD COLUMN delivery_recipient VARCHAR(100) NULL,
    ADD COLUMN delivery_address_line1 VARCHAR(180) NULL,
    ADD COLUMN delivery_address_line2 VARCHAR(180) NULL,
    ADD COLUMN delivery_city VARCHAR(80) NULL,
    ADD COLUMN delivery_state VARCHAR(80) NULL,
    ADD COLUMN delivery_postal_code VARCHAR(6) NULL,
    ADD COLUMN delivery_country VARCHAR(80) NULL,
    ADD COLUMN delivery_landmark VARCHAR(180) NULL;

CREATE INDEX idx_order_status_created ON orders(status, created_at);

ALTER TABLE orders
    ADD COLUMN request_fingerprint VARCHAR(64) NULL,
    ADD COLUMN delivery_phone VARCHAR(30) NULL,
    ADD COLUMN cart_revision BIGINT NULL;

ALTER TABLE inventory_reservations
    ADD COLUMN expires_at TIMESTAMP(6) NULL;

UPDATE inventory_reservations
SET expires_at = DATE_ADD(created_at, INTERVAL 15 MINUTE)
WHERE expires_at IS NULL;

ALTER TABLE inventory_reservations
    MODIFY COLUMN expires_at TIMESTAMP(6) NOT NULL,
    ADD INDEX idx_inventory_reservation_expiry (status, expires_at);

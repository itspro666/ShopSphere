CREATE TABLE orders(
 id VARCHAR(36) PRIMARY KEY,user_id VARCHAR(36) NOT NULL,user_email VARCHAR(190) NOT NULL,status VARCHAR(24) NOT NULL,
 payment_method VARCHAR(20) NOT NULL,total_amount DECIMAL(12,2) NOT NULL,currency CHAR(3) NOT NULL,idempotency_key VARCHAR(100) NOT NULL,
 provider_order_id VARCHAR(100),payment_key_id VARCHAR(100),failure_reason VARCHAR(300),created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uk_order_user_idempotency(user_id,idempotency_key),INDEX idx_order_user_created(user_id,created_at),CONSTRAINT chk_order_total CHECK(total_amount>0)
);
CREATE TABLE order_items(
 id VARCHAR(36) PRIMARY KEY,order_id VARCHAR(36) NOT NULL,product_id VARCHAR(36) NOT NULL,product_name VARCHAR(160) NOT NULL,
 quantity INT NOT NULL,unit_price DECIMAL(12,2) NOT NULL,CONSTRAINT fk_order_items_order FOREIGN KEY(order_id) REFERENCES orders(id),CONSTRAINT chk_order_qty CHECK(quantity>0)
);
CREATE TABLE outbox_events(id VARCHAR(36) PRIMARY KEY,topic VARCHAR(120) NOT NULL,aggregate_key VARCHAR(100) NOT NULL,payload LONGTEXT NOT NULL,created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),published_at TIMESTAMP(6) NULL,attempts INT NOT NULL DEFAULT 0,INDEX idx_outbox_pending(published_at,created_at));
CREATE TABLE processed_events(event_id VARCHAR(36) PRIMARY KEY,processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));

CREATE TABLE payments(
 id VARCHAR(36) PRIMARY KEY,order_id VARCHAR(36) NOT NULL UNIQUE,user_id VARCHAR(36) NOT NULL,user_email VARCHAR(190) NOT NULL,
 method VARCHAR(20) NOT NULL,status VARCHAR(20) NOT NULL,amount DECIMAL(12,2) NOT NULL,currency CHAR(3) NOT NULL,
 provider_order_id VARCHAR(100) NULL UNIQUE,provider_payment_id VARCHAR(100) NULL,created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 INDEX idx_payment_user(user_id),CONSTRAINT chk_payment_amount CHECK(amount>0)
);
CREATE TABLE outbox_events(id VARCHAR(36) PRIMARY KEY,topic VARCHAR(120) NOT NULL,aggregate_key VARCHAR(100) NOT NULL,payload LONGTEXT NOT NULL,created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),published_at TIMESTAMP(6) NULL,attempts INT NOT NULL DEFAULT 0,INDEX idx_outbox_pending(published_at,created_at));
CREATE TABLE processed_events(event_id VARCHAR(36) PRIMARY KEY,processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));

CREATE TABLE product_admin_audit (
    id VARCHAR(36) PRIMARY KEY,
    product_id VARCHAR(36) NOT NULL,
    sku VARCHAR(60) NOT NULL,
    product_name VARCHAR(160) NOT NULL,
    product_description VARCHAR(2000) NULL,
    product_category VARCHAR(80) NOT NULL,
    product_price DECIMAL(12,2) NOT NULL,
    available_stock INT NOT NULL,
    image_url VARCHAR(2048) NULL,
    action_type VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    actor_user_id VARCHAR(36) NOT NULL,
    actor_email VARCHAR(190) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_product_admin_audit_created (created_at),
    INDEX idx_product_admin_audit_product (product_id, created_at)
);

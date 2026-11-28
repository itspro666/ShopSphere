CREATE TABLE products(
 id VARCHAR(36) PRIMARY KEY,sku VARCHAR(60) NOT NULL UNIQUE,name VARCHAR(160) NOT NULL,description VARCHAR(2000),category VARCHAR(80) NOT NULL,
 price DECIMAL(12,2) NOT NULL,available_stock INT NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,version BIGINT NOT NULL DEFAULT 0,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),INDEX idx_product_category(category),INDEX idx_product_name(name),CONSTRAINT chk_product_price CHECK(price>0),CONSTRAINT chk_product_stock CHECK(available_stock>=0)
);
CREATE TABLE inventory_reservations(id VARCHAR(36) PRIMARY KEY,order_id VARCHAR(36) NOT NULL UNIQUE,status VARCHAR(20) NOT NULL,created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));
CREATE TABLE inventory_reservation_items(id VARCHAR(36) PRIMARY KEY,reservation_id VARCHAR(36) NOT NULL,product_id VARCHAR(36) NOT NULL,quantity INT NOT NULL,CONSTRAINT fk_res_item_res FOREIGN KEY(reservation_id) REFERENCES inventory_reservations(id),CONSTRAINT chk_res_qty CHECK(quantity>0));
CREATE TABLE outbox_events(id VARCHAR(36) PRIMARY KEY,topic VARCHAR(120) NOT NULL,aggregate_key VARCHAR(100) NOT NULL,payload LONGTEXT NOT NULL,created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),published_at TIMESTAMP(6) NULL,attempts INT NOT NULL DEFAULT 0,INDEX idx_outbox_pending(published_at,created_at));
CREATE TABLE processed_events(event_id VARCHAR(36) PRIMARY KEY,processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));

#!/bin/bash
set -e
mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS shopsphere_userdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shopsphere_productdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shopsphere_orderdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shopsphere_paymentdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'user_service'@'%' IDENTIFIED BY '${USER_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'product_service'@'%' IDENTIFIED BY '${PRODUCT_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'order_service'@'%' IDENTIFIED BY '${ORDER_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'payment_service'@'%' IDENTIFIED BY '${PAYMENT_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON shopsphere_userdb.* TO 'user_service'@'%';
GRANT ALL PRIVILEGES ON shopsphere_productdb.* TO 'product_service'@'%';
GRANT ALL PRIVILEGES ON shopsphere_orderdb.* TO 'order_service'@'%';
GRANT ALL PRIVILEGES ON shopsphere_paymentdb.* TO 'payment_service'@'%';
FLUSH PRIVILEGES;
SQL

#!/bin/bash
set -Eeuo pipefail

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD must be set}"
: "${USER_DB_PASSWORD:?USER_DB_PASSWORD must be set}"
: "${PRODUCT_DB_PASSWORD:?PRODUCT_DB_PASSWORD must be set}"
: "${ORDER_DB_PASSWORD:?ORDER_DB_PASSWORD must be set}"
: "${PAYMENT_DB_PASSWORD:?PAYMENT_DB_PASSWORD must be set}"
: "${USER_DB_MIGRATION_PASSWORD:?USER_DB_MIGRATION_PASSWORD must be set}"
: "${PRODUCT_DB_MIGRATION_PASSWORD:?PRODUCT_DB_MIGRATION_PASSWORD must be set}"
: "${ORDER_DB_MIGRATION_PASSWORD:?ORDER_DB_MIGRATION_PASSWORD must be set}"
: "${PAYMENT_DB_MIGRATION_PASSWORD:?PAYMENT_DB_MIGRATION_PASSWORD must be set}"

# Keep the root credential out of mysql's process arguments. The temporary
# option file is private to this process and removed on every exit path.
escape_option_value() {
    local value=$1
    value=${value//\\/\\\\}
    value=${value//\"/\\\"}
    value=${value//$'\n'/\\n}
    value=${value//$'\r'/\\r}
    printf '%s' "$value"
}

client_defaults="$(mktemp)"
chmod 600 "$client_defaults"
trap 'rm -f "$client_defaults"' EXIT
{
    printf '[client]\nuser=root\npassword="'
    escape_option_value "$MYSQL_ROOT_PASSWORD"
    printf '"\n'
} > "$client_defaults"

hex_encode() {
    printf '%s' "$1" | od -An -v -tx1 | tr -d ' \n'
}

set_account_password() {
    local account=$1
    local password=$2
    local password_hex
    password_hex="$(hex_encode "$password")"
    [[ -n "$password_hex" ]] || {
        printf 'Refusing an empty password for %s\n' "$account" >&2
        return 1
    }
    mysql --defaults-extra-file="$client_defaults" --protocol=socket <<SQL
SET @account_password = CONVERT(0x${password_hex} USING utf8mb4);
SET @account_sql = CONCAT('ALTER USER ''', '${account}', '''@''%'' IDENTIFIED BY ', QUOTE(@account_password));
PREPARE account_stmt FROM @account_sql;
EXECUTE account_stmt;
DEALLOCATE PREPARE account_stmt;
SQL
}

mysql --defaults-extra-file="$client_defaults" --protocol=socket <<'SQL'
CREATE DATABASE IF NOT EXISTS shopsphere_userdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shopsphere_productdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shopsphere_orderdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shopsphere_paymentdb CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'user_service'@'%';
CREATE USER IF NOT EXISTS 'product_service'@'%';
CREATE USER IF NOT EXISTS 'order_service'@'%';
CREATE USER IF NOT EXISTS 'payment_service'@'%';
CREATE USER IF NOT EXISTS 'user_service_migrator'@'%';
CREATE USER IF NOT EXISTS 'product_service_migrator'@'%';
CREATE USER IF NOT EXISTS 'order_service_migrator'@'%';
CREATE USER IF NOT EXISTS 'payment_service_migrator'@'%';
SQL

set_account_password 'user_service' "$USER_DB_PASSWORD"
set_account_password 'product_service' "$PRODUCT_DB_PASSWORD"
set_account_password 'order_service' "$ORDER_DB_PASSWORD"
set_account_password 'payment_service' "$PAYMENT_DB_PASSWORD"
set_account_password 'user_service_migrator' "$USER_DB_MIGRATION_PASSWORD"
set_account_password 'product_service_migrator' "$PRODUCT_DB_MIGRATION_PASSWORD"
set_account_password 'order_service_migrator' "$ORDER_DB_MIGRATION_PASSWORD"
set_account_password 'payment_service_migrator' "$PAYMENT_DB_MIGRATION_PASSWORD"

mysql --defaults-extra-file="$client_defaults" --protocol=socket <<'SQL'
-- Reconcile existing volumes too: remove any legacy/global/database-level
-- privileges (and grant options) before applying the intended least-privilege grants.
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'user_service'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'product_service'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'order_service'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'payment_service'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'user_service_migrator'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'product_service_migrator'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'order_service_migrator'@'%';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'payment_service_migrator'@'%';
SQL

mysql --defaults-extra-file="$client_defaults" --protocol=socket <<'SQL'
-- Runtime accounts are limited to application data operations.
GRANT SELECT, INSERT, UPDATE, DELETE ON shopsphere_userdb.* TO 'user_service'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON shopsphere_productdb.* TO 'product_service'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON shopsphere_orderdb.* TO 'order_service'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON shopsphere_paymentdb.* TO 'payment_service'@'%';

-- Flyway accounts additionally receive only the schema privileges used by
-- the versioned migrations (CREATE/ALTER/INDEX/REFERENCES).
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON shopsphere_userdb.* TO 'user_service_migrator'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON shopsphere_productdb.* TO 'product_service_migrator'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON shopsphere_orderdb.* TO 'order_service_migrator'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON shopsphere_paymentdb.* TO 'payment_service_migrator'@'%';
FLUSH PRIVILEGES;
SQL

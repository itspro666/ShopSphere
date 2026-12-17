#!/usr/bin/env python3
"""Static regression checks for database runtime/migration privilege separation."""
from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
SERVICES = {
    "user-service": ("user_service", "shopsphere_userdb", "USER_DB_MIGRATION_PASSWORD"),
    "product-service": ("product_service", "shopsphere_productdb", "PRODUCT_DB_MIGRATION_PASSWORD"),
    "order-service": ("order_service", "shopsphere_orderdb", "ORDER_DB_MIGRATION_PASSWORD"),
    "payment-service": ("payment_service", "shopsphere_paymentdb", "PAYMENT_DB_MIGRATION_PASSWORD"),
}


class DatabasePrivilegeSeparationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.init_sql = (ROOT / "database/init/01-create-databases.sh").read_text(encoding="utf-8")
        cls.compose = (ROOT / "docker-compose.yml").read_text(encoding="utf-8")

    def test_root_password_is_not_passed_as_mysql_process_argument(self):
        self.assertIn("mysql --defaults-extra-file=\"$client_defaults\"", self.init_sql)
        self.assertIn("chmod 600 \"$client_defaults\"", self.init_sql)
        self.assertIn("trap 'rm -f \"$client_defaults\"' EXIT", self.init_sql)
        self.assertNotRegex(self.init_sql, r"mysql\s+-uroot\s+-p")

    def test_existing_account_privileges_are_reset_before_granting(self):
        for username, _, _ in SERVICES.values():
            for account in (username, f"{username}_migrator"):
                revoke = f"REVOKE ALL PRIVILEGES, GRANT OPTION FROM '{account}'@'%';"
                self.assertIn(revoke, self.init_sql)

    def test_runtime_accounts_receive_only_data_privileges(self):
        self.assertNotIn("GRANT ALL PRIVILEGES", self.init_sql)
        for _, (username, schema, _) in SERVICES.items():
            grant = (
                f"GRANT SELECT, INSERT, UPDATE, DELETE ON {schema}.* "
                f"TO '{username}'@'%';"
            )
            self.assertIn(grant, self.init_sql)

    def test_flyway_accounts_receive_schema_and_data_privileges(self):
        for _, (username, schema, _) in SERVICES.items():
            account = f"{username}_migrator"
            grant = (
                "GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES "
                f"ON {schema}.* TO '{account}'@'%';"
            )
            self.assertIn(grant, self.init_sql)
            self.assertIn(f"CREATE USER IF NOT EXISTS '{account}'@'%';", self.init_sql)

    def test_each_service_uses_distinct_runtime_and_flyway_credentials(self):
        for service, (username, _, migration_password) in SERVICES.items():
            with self.subTest(service=service):
                self.assertIn(f"DB_USERNAME: {username}", self.compose)
                self.assertIn(f"DB_MIGRATION_USERNAME: {username}_migrator", self.compose)
                self.assertIn(
                    f"DB_MIGRATION_PASSWORD: ${{{migration_password}:?Configure {migration_password}}}",
                    self.compose,
                )
                app = ROOT / service / "src/main/resources/application.yml"
                content = app.read_text(encoding="utf-8")
                self.assertIn('user: "${DB_MIGRATION_USERNAME}"', content)
                self.assertIn('password: "${DB_MIGRATION_PASSWORD}"', content)

    def test_mysql_container_receives_all_migration_passwords(self):
        for _, (_, _, migration_password) in SERVICES.items():
            self.assertIn(
                f"{migration_password}: ${{{migration_password}:?Configure {migration_password}}}",
                self.compose,
            )


if __name__ == "__main__":
    unittest.main()

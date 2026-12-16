from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
SERVICES = ("user-service", "product-service", "order-service", "payment-service")


class ManagementEndpointIsolationTest(unittest.TestCase):
    def test_management_server_uses_private_port_for_every_service(self):
        for service in SERVICES:
            with self.subTest(service=service):
                config = (ROOT / service / "src/main/resources/application.yml").read_text()
                self.assertRegex(config, r"(?m)^management:\n  server:\n    port: \$\{MANAGEMENT_SERVER_PORT:9081\}$")
                self.assertIn("include: health,info,prometheus,metrics", config)

    def test_api_documentation_is_disabled_by_default(self):
        for service in SERVICES:
            with self.subTest(service=service):
                config = (ROOT / service / "src/main/resources/application.yml").read_text()
                self.assertIn("api-docs:\n    enabled:", config)
                disabled_defaults = re.findall(r"(?m)^    enabled:.*API_DOCS_ENABLED:false.*$", config)
                self.assertEqual(len(disabled_defaults), 2, "OpenAPI JSON and Swagger UI must both be opt-in")
                self.assertIn("swagger-ui:", config)

    def test_management_port_is_not_published_to_host(self):
        compose = (ROOT / "docker-compose.yml").read_text()
        self.assertNotRegex(compose, r"(?m)^\s*- [\"']?(?:127\.0\.0\.1:)?9081:9081")
        for service in SERVICES:
            with self.subTest(service=service):
                block = re.search(
                    rf"(?ms)^  {re.escape(service)}:\n(.*?)(?=^  [a-zA-Z0-9_-]+:\n|\Z)",
                    compose,
                )
                self.assertIsNotNone(block)
                self.assertIn("      - observability", block.group(1))

    def test_prometheus_scrapes_private_management_port(self):
        config = (ROOT / "observability/prometheus.yml").read_text()
        for service in SERVICES:
            with self.subTest(service=service):
                self.assertIn(f'{service}:9081', config)
        self.assertNotIn("user-service:8081", config)
        self.assertNotIn("product-service:8082", config)
        self.assertNotIn("order-service:8083", config)
        self.assertNotIn("payment-service:8084", config)


if __name__ == "__main__":
    unittest.main()

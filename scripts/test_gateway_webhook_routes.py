from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
GATEWAY_CONFIG = ROOT / "gateway" / "nginx.conf"


def exact_location_block(config, route):
    pattern = re.compile(r"(?m)^\\s*location\\s*=\\s*" + re.escape(route) + r"\\s*\\{(?P<body>[^{}]*)\\}", re.DOTALL)
    matches = list(pattern.finditer(config))
    if len(matches) != 1:
        raise AssertionError(f"expected exactly one exact location for {route}, found {len(matches)}")
    return matches[0].group("body")


def prefix_location_block(config, route):
    pattern = re.compile(r"(?m)^\\s*location\\s+" + re.escape(route) + r"\\s*\\{(?P<body>[^{}]*)\\}", re.DOTALL)
    matches = list(pattern.finditer(config))
    if len(matches) != 1:
        raise AssertionError(f"expected exactly one prefix location for {route}, found {len(matches)}")
    return matches[0].group("body")


class GatewayWebhookRoutingTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config = GATEWAY_CONFIG.read_text(encoding="utf-8")

    def assert_webhook_route(self, route, upstream):
        body = exact_location_block(self.config, route)
        self.assertRegex(body, r"(?m)^\\s*client_max_body_size\\s+256k\\s*;")
        self.assertRegex(body, rf"(?m)^\\s*proxy_pass\\s+http://{re.escape(upstream)}\\s*;")

    def test_whatsapp_webhook_is_routed_to_user_service_with_body_cap(self):
        self.assert_webhook_route("/api/webhooks/whatsapp", "user_service")

    def test_razorpay_webhook_is_routed_to_payment_service_with_body_cap(self):
        self.assert_webhook_route("/api/webhooks/razorpay", "payment_service")


class GatewayAdminOutboxRoutingTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config = GATEWAY_CONFIG.read_text(encoding="utf-8")

    def assert_outbox_route(self, service, upstream):
        route = f"/api/admin/outbox/{service}/"
        body = prefix_location_block(self.config, route)
        self.assertRegex(
            body,
            rf"(?m)^\\s*rewrite\\s+\\^/api/admin/outbox/{re.escape(service)}/\\(\\.\\*\\)\\$\\s+/api/admin/outbox/\\$1\\s+break\\s*;",
        )
        self.assertRegex(body, rf"(?m)^\\s*proxy_pass\\s+http://{re.escape(upstream)}\\s*;")

    def test_order_outbox_routes_to_order_service(self):
        self.assert_outbox_route("order", "order_service")

    def test_product_outbox_routes_to_product_service(self):
        self.assert_outbox_route("product", "product_service")

    def test_user_outbox_routes_to_user_service(self):
        self.assert_outbox_route("user", "user_service")

    def test_payment_outbox_routes_to_payment_service(self):
        self.assert_outbox_route("payment", "payment_service")


if __name__ == "__main__":
    unittest.main()

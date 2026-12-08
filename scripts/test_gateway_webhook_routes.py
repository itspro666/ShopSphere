from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
GATEWAY_CONFIG = ROOT / "gateway" / "nginx.conf"


def exact_location_block(config: str, route: str) -> str:
    """Return one exact-match Nginx location body without matching prefix routes."""
    pattern = re.compile(
        r"(?m)^\\s*location\\s*=\\s*" + re.escape(route)
        + r"\\s*\\{(?P<body>[^{}]*)\\}",
        re.DOTALL,
    )
    matches = list(pattern.finditer(config))
    if len(matches) != 1:
        raise AssertionError(
            f"expected exactly one exact location for {route}, found {len(matches)}"
        )
    return matches[0].group("body")


class GatewayWebhookRoutingTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config = GATEWAY_CONFIG.read_text(encoding="utf-8")

    def assert_webhook_route(self, route: str, upstream: str):
        body = exact_location_block(self.config, route)
        self.assertRegex(
            body,
            r"(?m)^\\s*client_max_body_size\\s+256k\\s*;",
            f"{route} must enforce the application webhook body limit at ingress",
        )
        self.assertRegex(
            body,
            rf"(?m)^\\s*proxy_pass\\s+http://{re.escape(upstream)}\\s*;",
            f"{route} must reach the owning service",
        )

    def test_whatsapp_webhook_is_routed_to_user_service_with_body_cap(self):
        self.assert_webhook_route("/api/webhooks/whatsapp", "user_service")

    def test_razorpay_webhook_is_routed_to_payment_service_with_body_cap(self):
        self.assert_webhook_route("/api/webhooks/razorpay", "payment_service")


if __name__ == "__main__":
    unittest.main()

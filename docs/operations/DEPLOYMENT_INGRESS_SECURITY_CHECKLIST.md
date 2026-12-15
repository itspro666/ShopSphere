# ShopSphere deployment ingress and network-security checklist

**Status:** Source-level deployment contract; production ingress has not been exercised.

## Intended network path

```text
Internet
  |
Cloudflare edge / Access policy
  |
Cloudflare Tunnel -> http://127.0.0.1:5174
  |
Frontend Nginx (frontend_gateway only)
  |
API Gateway Nginx
  +--> User, Product, Order, Payment services
Services -> backend_data (internal): MySQL, Redis, Kafka
Order <-> Product via order_product (internal)
```

The gateway and frontend do not join `backend_data`. Each service joins only its documented gateway network, with Order/Product sharing `order_product`.

## CI validation

Run `python3 scripts/verify-deployment-topology.py`. It renders the base and public Compose files with non-secret `.env.example`, checks internal network membership and loopback-only ports, syntax-checks both Nginx configurations using the pinned image, and validates unique Flyway migration versions. The workflow also checks webhook route body limits and read-only GitHub token permissions.

These checks do not start the application stack, contact Cloudflare, inspect production secrets, run migrations, or prove live firewall/provider configuration.

## Production prerequisites

- Use managed secrets and production OAuth/payment/webhook configuration.
- Keep Cloudflare Tunnel as the only public ingress; verify forged client-IP headers are replaced at the edge.
- Keep direct service, database, Redis, Kafka, Prometheus, and Grafana access closed.
- Verify Redis durability/failover/TLS, MySQL backup/restore, Kafka durability/retention, and external provider callbacks.
- Apply Flyway migrations only during an approved change window.
- Record external port-scan, tunnel, OAuth, backup/recovery, provider webhook, end-to-end checkout/refund, and security-review evidence before declaring production readiness.

## Go-live evidence record

Production readiness remains incomplete until the operator records reviewed deployment definitions, image digests, firewall and tunnel tests, OAuth/cookie tests, data-store recovery evidence, provider callback tests, end-to-end commerce tests, and rollback ownership.

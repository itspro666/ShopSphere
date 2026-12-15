# ShopSphere deployment ingress and network-security checklist

**Status:** Source-level deployment contract; production ingress has not been exercised.  
**Applies to:** `docker-compose.yml` plus `docker-compose.public.yml`.

## Intended network path

```text
Internet
  |
Cloudflare edge / Access policy (if configured)
  |
Cloudflare Tunnel connector
  |  origin: http://127.0.0.1:5174
  v
Frontend Nginx (frontend_gateway only)
  |
  | /api, /media, OAuth callback paths
  v
API Gateway Nginx (frontend_gateway + service-specific gateway networks)
  |
  +--> User Service     (gateway_user)
  +--> Product Service  (gateway_product)
  +--> Order Service    (gateway_order)
  +--> Payment Service  (gateway_payment)

Services --> backend_data (internal): MySQL, Redis, Kafka
Order Service <--> Product Service via order_product (internal)
```

The gateway and frontend do not join `backend_data`. The frontend joins only `frontend_gateway`. Each service joins the backend data network and only its own gateway network, except the documented Order/Product service-to-service network.

## Required ingress controls

- Configure the Cloudflare Tunnel public hostname to target only `http://127.0.0.1:5174`, the frontend overlay port. Do not create public hostnames for gateway, microservices, MySQL, Redis, Kafka, Prometheus, or Grafana.
- Keep the host firewall closed to unsolicited inbound traffic. A loopback Docker binding is not a substitute for a host firewall, Cloudflare account controls, or a verified tunnel configuration.
- Do not publish the gateway or any service on `0.0.0.0` or a public host interface. Current Compose port mappings are explicitly loopback-bound for local operator access.
- Keep the Cloudflare Tunnel connector and Docker host under the same administrative trust boundary. Restrict access to the host, Docker socket, Compose files, and tunnel credentials.
- If Cloudflare Access is used for operator endpoints, enforce strong identity and MFA at the edge in addition to ShopSphere's application-level ADMIN/MFA checks. Edge Access is not a replacement for backend authorization.

## Forwarded client IP and scheme

The User Service Compose configuration enables `AUTH_RATE_LIMIT_TRUST_CLOUDFLARE_IP=true`. The frontend forwards the incoming `CF-Connecting-IP` header to the API gateway, and the gateway forwards it to User Service. The gateway also normalizes the forwarded scheme used by the upstream.

This trust is safe only when the request path is constrained to Cloudflare Tunnel ingress and Cloudflare is the component setting `CF-Connecting-IP`. Before production:

1. Verify the tunnel is the only network path to the frontend origin.
2. Verify there is no direct public route to frontend, gateway, or User Service ports.
3. From an external test client, send a forged `CF-Connecting-IP` header through the public hostname and confirm Cloudflare replaces it with the actual visitor address before the application receives it.
4. Verify the User Service rate limiter keys requests by the Cloudflare-provided address and that direct origin access is blocked.
5. Confirm HTTPS scheme and secure OAuth/session-cookie behavior through the real Cloudflare hostname.

Do not enable trusted Cloudflare IP mode in a deployment where clients can bypass Cloudflare and connect directly to the origin. Do not treat an Nginx configuration syntax check as proof of header trust.

## Local checks automated in CI

Run:

```bash
python3 scripts/verify-deployment-topology.py
```

The script:
- renders both Compose files using the non-secret `.env.example`;
- checks the backend and Order/Product internal networks;
- checks each service's expected network membership;
- checks that all published ports bind to loopback;
- syntax-checks gateway and frontend Nginx configurations using the pinned Nginx image tag.

The GitHub Actions workflow `.github/workflows/deployment-config.yml` runs this validation on pushes and pull requests. It does not start the application stack, contact Cloudflare, validate the live firewall, or verify provider callbacks.

## Production changes requiring explicit operator approval

- Replace all example/local credentials with managed secrets; do not reuse `.env.example` values.
- Set production-only OAuth redirect URLs, secure cookies, exact CORS origins, mail/SMS/payment provider settings, webhook secrets, and admin MFA encryption keyring.
- Decide whether host-loopback ports are needed at all in production. If not, remove the operator port publications in the production deployment definition rather than assuming loopback equals no exposure.
- Confirm Redis persistence, backup, restore, failover, TLS/authentication, memory headroom, and eviction policy.
- Confirm MySQL backup/restore, least-privilege service accounts, TLS policy, migration order, and disaster-recovery objectives.
- Configure Kafka durability, replication, retention, consumer lag alerts, and dead-letter operational ownership appropriate to the deployment scale.
- Restrict Prometheus/Grafana to the observability network and authenticated operator access; do not publish dashboards publicly.
- Review actuator and API documentation exposure at the gateway and service network layers.
- Validate Cloudflare Tunnel origin behavior, forwarded headers, request size limits, timeouts, WebSocket needs, and rate limits using the actual production hostname.
- Exercise customer and ADMIN authorization, checkout, payment callbacks, refunds, email/SMS, WhatsApp, OAuth, and recovery flows in a non-production environment.

## Go-live evidence record

Do not mark production readiness complete until an operator records:
- reviewed production Compose/rendered deployment definition and image digests;
- external port scan and host firewall review;
- Cloudflare Tunnel origin and forged-header test results;
- OAuth callback and cookie test results;
- Redis/MySQL/Kafka backup and recovery evidence;
- provider webhook delivery and signature verification evidence;
- end-to-end checkout, refund, and notification test evidence;
- security review approval and rollback owner.

This checklist intentionally distinguishes CI syntax/topology validation from deployment evidence. The repository's current CI passing does not establish that a real Cloudflare Tunnel, host firewall, external DNS, production secret manager, or payment provider has been configured correctly.

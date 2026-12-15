# ShopSphere Network Security Contract

## Docker Compose network boundaries

The Compose topology separates ingress, service-to-service traffic, data infrastructure, and outbound provider access.

- `gateway` joins the dedicated `frontend_gateway` network plus the four service-facing gateway networks and routes HTTP traffic to the corresponding service.
- The optional public storefront container joins only `frontend_gateway`; it can reach the API gateway without sharing a network directly with User, Product, Order, or Payment Service.
- Each application service joins its own gateway-facing network (which also provides that service's outbound route) and the internal backend-data network.
- MySQL, Redis, and Kafka join the internal `backend_data` network. Application services join that network to reach their infrastructure dependencies.
- Order Service and Product Service share the dedicated internal `order_product` network because Order Service calls Product Service directly for catalogue/inventory operations.
- The observability network is separate; Prometheus joins it and the internal data network to scrape service metrics, while Grafana joins only the observability network.

The shared `backend_data` network is marked `internal: true`. It is not intended as an application-to-application network: services are not attached to one another's dedicated ingress networks. The only deliberate service-to-service connection is Order-to-Product.

## Host-published ports

The current Compose file binds development ports to host loopback (127.0.0.1), not all host interfaces. This is a local-development convenience, not a production ingress policy. A production deployment must not publish database, Redis, Kafka, or individual application-service ports. Publish only the approved gateway/tunnel ingress and keep infrastructure endpoints on private networks.

## Trusted proxy and Cloudflare contract

The gateway currently uses `CF-Connecting-IP` as the Nginx authentication rate-limit key. This header is trustworthy only when public traffic reaches the gateway exclusively through the configured Cloudflare Tunnel/edge path, which must overwrite client-supplied copies. Do not expose the gateway directly to arbitrary internet clients while relying on that header.

Application-level user-service abuse controls accept CF-Connecting-IP only when AUTH_RATE_LIMIT_TRUST_CLOUDFLARE_IP=true; the default is false and direct deployments therefore continue to use the socket peer address. The supplied Compose topology enables the flag because user-service and gateway are the only members of the dedicated gateway_user ingress network, and the gateway explicitly forwards the header unchanged. The frontend proxy preserves the Cloudflare visitor header. This is safe only when the production Cloudflare Tunnel targets the frontend/gateway path, Cloudflare overwrites client-supplied CF-Connecting-IP, and individual service ports are not publicly reachable. A missing header falls back to the socket peer; a malformed non-empty header is rejected with HTTP 400. Do not enable this flag in another topology until the equivalent exclusive-proxy and header-overwrite contract is deployed and verified. This setting does not enable framework-wide forwarded-header trust.

The Compose file does not provision Cloudflare Tunnel itself. Deployment must separately configure the tunnel to target the gateway only and must restrict direct access to the gateway from untrusted networks.

## Production OAuth transport contract

User Service validates the OAuth transport configuration when APP_ENV is production or prod:

- SESSION_COOKIE_SECURE must be true; OAuth state/authorization-request sessions must not use a browser cookie that can be sent over plain HTTP.
- OAUTH2_REDIRECT_BASE_URL, OAUTH2_FRONTEND_SUCCESS_URL, and OAUTH2_FRONTEND_FAILURE_URL must be HTTPS URLs with non-local hosts and no embedded user-info.
- The frontend success and failure URLs must share the same origin so the short-lived OAuth exchange code cannot be redirected to a different configured frontend origin.
- Development may continue to use localhost HTTP URLs. The production check validates transport shape, not domain ownership; deployment must still confirm the exact callback URLs registered with Google/Facebook and the intended public frontend/API hostnames.

The production OAuth validation is source-implemented with focused configuration test source. It has not been compiled or executed.

## Verification still required

- Review the effective rendered Compose topology and confirm every service has only the intended network memberships.
- Validate DNS and connectivity for MySQL, Redis, Kafka, Gateway-to-service routing, and Order-to-Product calls.
- Validate the production tunnel/edge header overwrite policy and confirm direct gateway ingress is blocked.
- Confirm the production deployment publishes no service or infrastructure ports.
- Run the relevant authorization, rate-limit, and network isolation integration checks.

These checks have not been run as part of this implementation increment.

## Explicit Compose environment requirements (2026-11-29)

- Compose now requires explicit `APP_ENV`, `PAYMENT_PROVIDER`, and all five MySQL root/service database passwords instead of silently falling back to development values when variables are absent.
- `.env.example` now declares `APP_ENV=development` for local setup. Its sample credentials remain development-only and must all be replaced before deployment.
- This prevents an incomplete environment from silently selecting a development runtime/payment mode or fallback database credentials. It does not validate the strength or production suitability of values supplied by an operator; deployment secret review remains required.
- No Compose rendering, container startup, or deployment validation was run.


The Nginx fallback is a coarse per-proxy-peer bucket when Cloudflare metadata is absent (for example, local development behind the frontend proxy); it is a fail-safe fallback, not a substitute for the production Cloudflare visitor-IP contract.


## Redis session-version state durability

Redis also stores per-user JWT session-version values used by the shared authentication filter. These values are security state, not disposable cache entries: loss or eviction of an acknowledged revocation could make an older access token valid again if its version matched the restored value.

The active `docker-compose.yml` configures AOF persistence, `appendfsync always`, and `maxmemory-policy noeviction` for this reason. Synchronous fsync increases write latency and is a deliberate local Compose trade-off. Production must provide an equivalent durable, non-evicting store for session-version state. Do not flush or restore stale Redis data while continuing to trust the current JWT signing key. If the session-version dataset is lost or integrity is uncertain, rotate the shared JWT signing key across all validating services as a coordinated operation to invalidate outstanding tokens.

See [Session Lifecycle](../security/SESSION_LIFECYCLE.md) for the token contract and acceptance checks. Redis restart, persistence, failure, and cross-service revocation checks remain unverified.

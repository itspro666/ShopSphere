# ShopSphere Endpoint Authorization Matrix

**Review date:** 2026-12-07  
**Scope:** Source-level route and controller authorization review for the Phase 1 branch.  
**Status:** Inventory reviewed; runtime authorization verification is still pending.

This matrix records the intended access boundary visible in the current service security configurations and controller/service annotations. It is not a substitute for negative authorization tests or deployment verification.

## User Service

| Route | Access | Enforcement / notes |
|---|---|---|
| `POST /api/auth/register/request-otp`, `POST /api/auth/register/verify-otp` | Public | Registration flow; OTP validity and expiry enforced by service. |
| `POST /api/auth/login` | Public | Credential verification, rate limiting, and restricted admin MFA ticket flow. |
| `POST /api/auth/password/forgot/request-otp`, `POST /api/auth/password/forgot/reset` | Public | Reset challenge verification; request endpoint is rate-limited. |
| `GET /api/auth/oauth/providers`, `POST /api/auth/oauth/exchange` | Public | Exchange code is short-lived and single-use. |
| `/oauth2/**`, `/login/oauth2/**` | Public protocol endpoints | OAuth state/session handling and provider identity validation apply. |
| `POST /api/auth/admin-mfa/enroll/start`, `/enroll/confirm`, `/challenge` | Public ticket endpoints | Require restricted, short-lived, single-use MFA tickets; they do not accept an ordinary customer session as proof. |
| `POST /api/auth/admin-mfa/recovery-codes/regenerate` | ADMIN after MFA | HTTP matcher, controller annotation, and service check require an MFA-authenticated administrator. |
| `POST /api/auth/admin-mfa/replacement/start` | ADMIN after MFA + current TOTP | HTTP matcher and controller require ADMIN; service verifies the JWT's completed MFA claim and a fresh, non-replayed current TOTP code before issuing a REPLACE ticket. |
| `POST /api/auth/admin-mfa/replacement/enroll/start` | Short-lived REPLACE ticket | Ticket is bound to an eligible admin, re-read after account lock, attempt-limited, and expires after five minutes. |
| `POST /api/auth/admin-mfa/replacement/confirm` | Short-lived REPLACE ticket + new TOTP | Activates the new factor only after proof of possession; atomically replaces recovery-code hashes and returns a new one-time recovery-code set. |
| `GET /api/auth/health`, `/actuator/**`, API docs | Public | Operational endpoints; production exposure should be reviewed separately. |
| `POST /api/webhooks/whatsapp`, `GET /api/webhooks/whatsapp` | Public provider callback | GET requires configured verify token; POST requires HMAC signature and configured phone-number ID. |
| Password change, phone OTP, WhatsApp verification request/status, and `/api/users/**` | Authenticated | Default security rule; user identity comes from verified JWT principal. |

## Product Service

| Route | Access | Enforcement / notes |
|---|---|---|
| `GET /api/products`, `GET /api/products/categories`, `GET /api/products/{id}` | Public | Active catalogue only. The broad public GET matcher is preceded by explicit admin route matchers. |
| `GET /media/{filename}` | Public | Reads normalized, server-hosted JPEG media through root-confined storage. |
| `GET /api/ai/health` | Public | Health endpoint. |
| `POST /api/ai/ask` | Authenticated | Default security rule. |
| `POST /api/products` (legacy create) | ADMIN | Explicit HTTP matcher, controller annotation, and service annotation. |
| `/api/products/admin` and `/api/products/admin/**` | ADMIN | Explicit HTTP matcher plus controller and service-level checks for administrative operations. |
| `/actuator/health/**`, `/actuator/info`, `/actuator/prometheus`, `/actuator/metrics/**` | Public in current configuration | Other actuator routes are not explicitly permitted by the service matcher. Confirm intended metrics exposure and restrict it at the gateway/network in production. |

## Order Service

| Route | Access | Enforcement / notes |
|---|---|---|
| `/api/cart/**` | Authenticated | All cart operations derive the account ID from the verified JWT principal. |
| `/api/orders/**` | Authenticated | Create, checkout, history, detail, and cancellation are scoped to the authenticated user in the service layer. |
| `/actuator/health/**`, `/actuator/info`, `/actuator/prometheus`, `/actuator/metrics/**` | Public in current configuration | Other actuator routes are not explicitly permitted by the service matcher. Confirm intended metrics exposure and restrict it at the gateway/network in production. |
| OpenAPI JSON and Swagger UI | Disabled by default; operator opt-in via `API_DOCS_ENABLED=true` | Both `springdoc.api-docs.enabled` and `springdoc.swagger-ui.enabled` default to false. Deployment CI asserts these defaults; enable only in a trusted development environment. |

No separate Order Service customer-facing admin controller was found in the reviewed source tree.

## Payment Service

| Route | Access | Enforcement / notes |
|---|---|---|
| `/api/payments/**` | Authenticated | Verification and mock completion load payment records by order ID and authenticated user ID. Mock completion is restricted to explicit development mock mode. |
| `/api/webhooks/razorpay` | Public provider callback | Signature and provider event ID are required; event claim and payment/refund state changes share a transaction. |
| `/api/admin/**` | ADMIN | Explicit HTTP role matcher; administrative services also apply method-level ADMIN checks. |
| `/actuator/health/**`, `/actuator/info`, `/actuator/prometheus`, `/actuator/metrics/**`, API docs | Public in current configuration | Other actuator routes are not explicitly permitted by the service matcher. Confirm intended metrics exposure and restrict it at the gateway/network in production. |

## Shared transactional-outbox administration

The common module exposes `/api/admin/outbox/dead` and `POST /api/admin/outbox/{id}/replay`. The controller is class-level ADMIN-protected. Each service reads and mutates only its own database's outbox records.

The gateway exposes service-qualified paths to select the owning database:

- `/api/admin/outbox/order/**` → Order Service
- `/api/admin/outbox/product/**` → Product Service
- `/api/admin/outbox/user/**` → User Service
- `/api/admin/outbox/payment/**` → Payment Service

The gateway rewrites each service-qualified path to the common controller path. The legacy unqualified path continues to target Payment Service.

## Verification still required

- Execute anonymous, CUSTOMER, and ADMIN access tests for every route family.
- Verify JWT role filtering and ADMIN MFA assurance across all four services.
- Verify customer ownership isolation for cart, order, and payment operations.
- Verify webhook signature rejection, duplicate event handling, and malformed payload rejection.
- Verify service-qualified outbox gateway routing and ADMIN denial through the gateway.
- Review actuator and API documentation exposure for the intended production deployment.

No runtime tests, builds, Docker/Nginx checks, provider callbacks, or migrations were run for this source review. Keep Phase 1 IN PROGRESS until the required local verification evidence is recorded.


### User Service — administrator dual-control recovery
| Method | Route | Access | Additional enforcement |
|---|---|---|---|
| POST | `/api/auth/admin-mfa/operator-recovery/requests` | ADMIN | Completed MFA session, fresh TOTP, target is another eligible ADMIN, case and reason required |
| GET | `/api/auth/admin-mfa/operator-recovery/requests` | ADMIN | Completed MFA session; lists unexpired pending requests |
| POST | `/api/auth/admin-mfa/operator-recovery/requests/{id}/approve` | ADMIN | Fresh non-replayed TOTP; approver differs from requester and target; locks request/target; clears MFA/recovery factors and revokes sessions |
| POST | `/api/auth/admin-mfa/operator-recovery/requests/{id}/cancel` | ADMIN | Completed MFA session; requester only; pending requests only |


## Source review correction — actuator matcher precision (2026-12-07)

The service security configurations do not permit the blanket `/actuator/**` path. They explicitly permit health descendants, info, Prometheus, and metrics descendants; other actuator routes fall through to authentication. The service rows above now reflect the actual matcher list. API documentation routes are separately public in the current source and must be reviewed/disabled or gateway-restricted for production.


## Payment API documentation default (2026-12-09)

Payment Service OpenAPI JSON and Swagger UI are disabled by default through `API_DOCS_ENABLED=false`. Enabling either documentation surface requires an explicit operator opt-in in a trusted environment. The security matcher retains its local-development allow rules, but the production-safe application default prevents those endpoints from being instantiated unless opted in. Deployment CI checks both defaults in the service configuration.


### Payment API documentation configuration correction (2026-12-09)

The Payment Service OpenAPI JSON and Swagger UI are not public by default. Both discovery surfaces are disabled unless `API_DOCS_ENABLED=true` is explicitly supplied. The deployment topology validator checks these exact defaults. This is a configuration and CI assertion; production ingress policy must still be verified separately.

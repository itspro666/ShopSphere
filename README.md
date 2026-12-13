# ShopSphere — Microservices Project

A backend-first, independently deployable Spring Boot microservices platform. This V3 is a substantial replacement for the earlier single-module starter. It is designed for an interview portfolio and local development on Java 21 / Windows 11.

> Important: this is a production-style learning implementation, not a claim of production certification. Run the build and end-to-end checks on your machine before presenting it as verified. Payment keys, SMTP credentials, SMS provider and Gemini API key are external services and are not included.

## Architecture

```text
React storefront / Swagger
             |
     Nginx API Gateway :8080
             |
  +----------+-----------+----------------+----------------+
  |                      |                |                |
User Service           Product          Order           Payment &
:8081                  Service          Service         Notification
Identity/OTP/JWT       :8082            :8083           :8084
  |                      |                |                |
user DB                product DB       order DB        payment DB
  +----------------------+----------------+----------------+
                         |
                    Kafka (KRaft)
                         |
             Redis (cart + catalog cache)
```

Each service is a separate Spring Boot executable and has its own Flyway migrations and database schema. The `common` module contains shared JWT verification, event envelopes and transactional outbox infrastructure; it is a library, not a running service.

### React storefront (frontend)

The `frontend/` directory contains the React + TypeScript + Vite customer storefront. It includes responsive category discovery, catalogue search/filter/sort, product detail pages and a browser-persisted cart. Product data remains owned by the product service; the storefront does not trust client-side prices or stock as order authority. See `frontend/README.md` for local development and validation commands. The cart-to-checkout handoff remains intentionally disabled until the order API accepts and persists a delivery address and the Razorpay initiation/status contract is wired to the browser.

### Services and implemented capabilities

| Service | Implemented capabilities |
|---|---|
| `user-service` | Registration by email OTP, login, BCrypt password hashing, 15-minute JWT, separate forgot-password OTP and authenticated password change, optional phone OTP verification, roles |
| `product-service` | Public product catalogue/search/details and image URLs, ADMIN-only product creation, stock reservation and release, Redis-backed short catalogue cache, Gemini-grounded AI shopping assistant with local fallback |
| `order-service` | Redis cart, server-side product price lookup, delivery phone-verification gate, `Idempotency-Key`, order status endpoint, saga coordinator |
| `payment-service` | Razorpay Orders API adapter, server-side checkout signature verification, provider payment status/amount/currency validation, captured/failed webhook signature verification, development-only mock provider, order notification email/log adapter |
| `common` | JWT filter, transaction outbox, Kafka relay, event envelope, idempotent-consumer record, Kafka retry + dead-letter publishing |

## Order saga / Kafka flow

1. `POST /api/orders` or `POST /api/orders/checkout` creates `PENDING_INVENTORY` and stores `OrderPlaced` in the same database transaction in the order outbox.
2. The product service consumes `OrderPlaced`, locks product rows, reserves all requested stock atomically and publishes `InventoryReserved` or `InventoryRejected`.
3. The order service consumes the inventory result. On success it stores `PaymentRequested` in its outbox.
4. The payment service consumes `PaymentRequested`. COD becomes `COD_PENDING` and is authorized for order confirmation. Razorpay mode creates a provider order and publishes `PaymentInitiated` with the Razorpay order id and public key id.
5. The client polls `GET /api/orders/{id}`. When the state is `AWAITING_PAYMENT`, it launches Razorpay Checkout (future frontend) and posts checkout fields to `POST /api/payments/verify`.
6. Payment service verifies the signature with the server-side secret and fetches payment details from Razorpay. Only a matching `captured` payment causes `PaymentSucceeded`.
7. Order service confirms the order and publishes `OrderConfirmed`; product service finalizes the reservation. On payment failure/cancellation it publishes `OrderCancelled`, and product service releases reserved stock.

The outbox gives at-least-once event publication. Consumers persist processed event IDs in the same transaction as their state change. Duplicate events therefore do not normally repeat the business mutation. A process crash after broker publish but before marking an outbox row can cause a duplicate message; consumers are designed to deduplicate it. Kafka listener failures are retried and then sent to `<topic>.DLT`.

## Prerequisites

- JDK 21
- Maven 3.9+
- Docker Desktop with Docker Compose v2
- Ports 8080–8084, 3307, 6379, 9092 available

On a 16 GB RAM laptop, the Java containers are capped at 768 MB each and Kafka at 1 GB; enable Prometheus/Grafana only when needed.

## Canonical project startup (Windows 11 / PowerShell)

**Use the existing startup manager as the single supported normal startup command. Do not create additional startup scripts or duplicate startup entrypoints.**

From the repository root (`D:\\ShopSphere` in the current local setup), open PowerShell and run:

```powershell
cd D:\\ShopSphere
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
& ".\\ShopSphere-Public-Startup-Manager(1).ps1"
```

The essential command that starts the project is:

```powershell
& ".\\ShopSphere-Public-Startup-Manager(1).ps1"
```

This existing script builds the production frontend, starts the existing Docker Compose services, checks the backend and AI routes, prepares a Cloudflare Quick Tunnel, applies its temporary HTTPS OAuth settings, and prints the local and public storefront URLs. Keep the terminal, Docker Desktop, and this computer running while the public tunnel is in use. Quick Tunnel URLs are temporary and change on a later run.

**For future AI coding agents and maintainers:**
- Treat `ShopSphere-Public-Startup-Manager(1).ps1` as the canonical startup script for this checkout. Read and reuse it; do not create another `.ps1`, `.bat`, shell script, launcher, or alternate startup manager.
- Do not replace the normal startup flow with a separate `docker compose up` command. Use the existing manager unless the user explicitly requests a different workflow.
- Do not modify `.env` files, print secrets, delete Docker volumes/databases, or use `docker compose down` / `--remove-orphans` as routine cleanup.
- Do not weaken or bypass service health checks to make startup appear successful. Diagnose and fix the underlying service/configuration problem.
- Preserve the existing frontend, AI Service, Qdrant data, and other persistent project data when troubleshooting.
- The manager can complete the public startup sequence while reporting an AI model warning. A message such as `MISSING:nomic-embed-text` means the embedding model is unavailable to Ollama; report that limitation accurately rather than claiming all AI inference is ready.

The general build/setup instructions below are for initial setup or deliberate maintenance, not a replacement for the canonical everyday startup command.

## Run on Windows 11 (PowerShell)

1. Extract this ZIP to a new folder such as `D:\ShopSphere-V3`. Do not overwrite your old `D:\user-service` project or the earlier interview ZIP.
2. Keep your existing local `.env` file and its values. This source archive intentionally excludes `.env`, `.env.*`, and other environment files. When updating an existing checkout, copy your existing local `.env` into the project root yourself; do not commit or share it. For a fresh setup, create `.env` privately using the variable names referenced in `docker-compose.yml` and your own generated secrets/provider credentials.

3. Keep `PAYMENT_PROVIDER=mock` only for the first local run. The mock is a simulation and must never be described as a real charge. `MOCK_PAYMENT_ENABLED=true` is a local-only switch; set it to `false` outside local development. Never use sample secrets in a shared or deployed environment.
4. Build and test all modules from the repository root. Do not continue unless Maven reports `BUILD SUCCESS`:

```bash
mvn clean verify
```

5. Build and start the infrastructure and four services:

```bash
docker compose up --build -d
```

The Dockerfile packages the executable JARs created by the previous Maven step. This avoids downloading the same Maven dependencies again inside each Docker image. If `mvn clean verify` fails, fix that failure first; Docker needs the JARs under each service's `target` directory.

6. Follow startup:

```powershell
docker compose ps
docker compose logs -f user-service product-service order-service payment-service
```

7. Swagger URLs:

- Gateway: `http://localhost:8080`
- User: `http://localhost:8081/swagger-ui.html`
- Product / AI: `http://localhost:8082/swagger-ui.html`
- Order / cart: `http://localhost:8083/swagger-ui.html`
- Payment: `http://localhost:8084/swagger-ui.html`

The API gateway routes requests through `http://localhost:8080`. The direct service ports are exposed for learning/debugging.

## First-run setup and test flow

### 1. Create a customer

`POST http://localhost:8080/api/auth/register/request-otp`

```json
{
  "name": "Demo Customer",
  "email": "customer@example.com",
  "password": "ShopSphere@123",
  "phone": "+919876543210"
}
```

Default `MAIL_MODE=console` and `SMS_PROVIDER=console` are local adapters. They print OTP codes to the `user-service` logs. This is intentionally not a production delivery mode:

```powershell
docker compose logs -f user-service
```

Verify email:

`POST /api/auth/register/verify-otp`

```json
{"email":"customer@example.com","otp":"123456"}
```

The response includes a JWT access token. Use `Authorization: Bearer <token>` for protected APIs. JWT expires in 15 minutes. Phone verification returns a refreshed JWT with `phoneVerified=true`.

### 2. Verify phone (required for delivery)

`POST /api/auth/phone/request-otp`

```json
{"phone":"+919876543210"}
```

Then `POST /api/auth/phone/verify-otp`:

```json
{"otp":"123456"}
```

Phone number is optional at registration. Delivery checkout is blocked until a supplied phone is verified. In local console mode the SMS code is visible in service logs only.

### 3. Promote a test account to ADMIN and seed products

For local portfolio setup only, run in PowerShell:

```powershell
docker compose exec mysql mysql -uuser_service -plocalUserDb_change_me shopsphere_userdb -e "UPDATE users SET role='ADMIN' WHERE email='customer@example.com';"
```

If your PowerShell does not have the `.env` variable loaded into its process, use the password value configured in `.env` for this local command. Log in again after promoting the account so the JWT contains the ADMIN role.

Seed catalogue products:

```powershell
Get-Content .\scripts\seed-products.sql | docker compose exec -T mysql mysql -uproduct_service -p"localProductDb_change_me" shopsphere_productdb
```

If you changed `PRODUCT_DB_PASSWORD`, use that password instead. Create additional products with `POST /api/products` as ADMIN.

### 4. AI shopping assistant

`POST /api/ai/ask` (JWT required)

```json
{"question":"Suggest affordable audio products under 3000 rupees"}
```

Without `GEMINI_API_KEY`, the service returns a local catalogue fallback. With a valid key it sends only a bounded catalogue snapshot and the user's question to the configurable Gemini model. The assistant is instructed to ground claims in catalogue data and not invent stock or prices. External Gemini use is subject to Google's API availability, terms and quotas.

### 5. Cart and order

Add a cart item:

`POST /api/cart/items`

```json
{"productId":"<product-id-from-catalogue>","quantity":1}
```

Checkout cart:

`POST /api/orders/checkout` with header `Idempotency-Key: checkout-demo-001`

```json
{"paymentMethod":"COD","delivery":true}
```

For a delivery order the JWT must have `phoneVerified=true`. To create an order without delivery, set `delivery:false`. You can also create an order directly with `POST /api/orders` and an `items` array.

Poll `GET /api/orders/{orderId}` until it moves through `PENDING_INVENTORY` → `PAYMENT_PENDING` → `CONFIRMED` (COD) or `AWAITING_PAYMENT` (Razorpay).

### 6. Mock payment vs Razorpay test mode

**Local mock:** keep `PAYMENT_PROVIDER=mock`. It creates a fake provider order only for local integration practice. When the order reaches `AWAITING_PAYMENT`, call `POST /api/payments/mock/complete`:

```json
{"orderId":"<order-id>"}
```

This deliberately marked development-only endpoint simulates success. It does not contact a bank or move money.

**Razorpay test mode:** set `PAYMENT_PROVIDER=razorpay` and fill `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` from your Razorpay test-mode dashboard. Recreate the payment service:

```powershell
docker compose up -d --build payment-service
```

A same-origin test harness is available at `http://localhost:8080/demo-checkout.html`. Paste the customer JWT and an `AWAITING_PAYMENT` order ID; it loads Razorpay Checkout using the `providerOrderId` and `paymentKeyId` returned by the order status API. A React frontend can replace this harness later. This test harness loads Razorpay Checkout from Razorpay over the internet. Post `orderId`, `razorpayOrderId`, `razorpayPaymentId`, and `razorpaySignature` to `/api/payments/verify`. Configure the Razorpay webhook endpoint to `https://<your-public-host>/api/webhooks/razorpay`, subscribe to `payment.captured` and `payment.failed`, and use the exact webhook secret configured in `.env`. Never expose the key secret or webhook secret to a browser. Do not use live payment keys for a student demo.

Payment confirmation requires a matching server-side provider response with captured status, expected amount, currency and provider-order reference. Webhooks are also signature-checked and idempotently applied.

## Forgot password and password change

- Forgot password: `POST /api/auth/password/forgot/request-otp`, then `POST /api/auth/password/forgot/reset` with email, OTP and new password.
- Authenticated change: `POST /api/auth/password/change` with current and new passwords.
- OTP purposes `EMAIL_VERIFICATION`, `PASSWORD_RESET`, and `PHONE_VERIFICATION` are separate. OTPs are HMAC-hashed, expire in 5 minutes, are single-use, limited to five attempts, and have a 60-second resend cooldown.
- Passwords require 8–128 characters with uppercase, lowercase, digit and special character; whitespace is rejected.

## Optional SMS, SMTP and observability

- Gmail: set `MAIL_MODE=smtp`, `MAIL_FROM`, `MAIL_USERNAME`, and a Gmail App Password in `MAIL_APP_PASSWORD`. Never use the normal Gmail account password. SMTP sends registration, password-reset and order-notification emails.
- SMS: set `SMS_PROVIDER=twilio` and the Twilio account SID, auth token and verified sender number. SMS may incur charges; console mode is not a real SMS provider.
- AI: set `GEMINI_API_KEY` and optionally `GEMINI_MODEL`.
- Metrics stack: `docker compose --profile observability up -d prometheus grafana`; Prometheus is at `http://localhost:9090`, Grafana at `http://localhost:3000`.

## Important engineering notes / known boundaries

- The four deployable services have separate schemas and DB principals. For a real production deployment use separate managed database instances or isolated network/security boundaries, rotated secrets, TLS, backups and least-privilege DB grants. MySQL 8.4 defaults to `caching_sha2_password`; the Compose service does not pass the removed `default_authentication_plugin` option.
- JWT is shared-secret HS256 for this portfolio. Production should consider asymmetric signing/rotation, refresh-token rotation, revocation strategy and a dedicated identity provider.
- The local compose database uses one MySQL container hosting four separate service schemas. This is convenient for development, not equivalent to four independent production database clusters.
- The outbox publisher uses a bounded `FOR UPDATE SKIP LOCKED` batch inside a database transaction and publishes at least once; the current implementation waits for broker acknowledgements before committing that batch. This keeps the implementation simple for the local portfolio but holds DB locks during broker acknowledgement, so production should use a claim/lease design with short DB transactions. Monitor outbox age/attempt counts and DLQ volume; build operator replay tooling before production.
- Event consumers rely on per-service `processed_events` deduplication. Cross-service Kafka/DB transactions are not claimed to be exactly-once. SMTP is an external side effect in the notification consumer and can be duplicated after a crash between sending and DB commit; a dedicated durable email outbox and provider-level idempotency are required before production.
- Order saga uses compensating inventory release. A real store also needs expiry/cleanup of abandoned reservations and payment reconciliation jobs.
- Razorpay integration is ready for test-mode credentials and server-side checkout/webhook verification. Product browsing and cart UI are available in the React storefront, but a complete browser checkout still needs delivery-address persistence, Razorpay Checkout handoff, order polling and payment-result UX. The project does not include live credentials, merchant onboarding, refund workflow, dispute workflow or settlement reconciliation.
- SMS is an abstraction with console and Twilio adapters. Twilio is an external paid/credited provider; credentials are intentionally absent.
- The payment-service ORDER_EVENTS consumer handles payment requests and order notifications in one consumer group, so both paths share a consistent deduplication boundary. It sends SMTP email when configured; in console mode it logs a masked recipient and does not send email.
- Admin bootstrap is a manual local SQL action for learning. Production requires audited RBAC administration and MFA.
- Tests cover cryptographic helpers and key domain behavior; still run full `mvn clean verify`, Docker smoke tests, concurrency tests and security review before an interview demo or deployment.

## Interview explanation

Use the story: *database-per-service microservices + JWT resource-server validation + transactional outbox + Kafka saga choreography + idempotent consumers + compensating inventory transactions + provider-verified payment + optional grounded AI assistant.* Explain at-least-once delivery and why consumers are idempotent; do not call it exactly-once processing. Demonstrate COD or local mock payment first, then Razorpay test mode only after provider setup.

## References used for design research

- Spring Boot 3.5 system requirements and current supported Java/toolchain matrix: https://docs.spring.io/spring-boot/3.5/system-requirements.html
- Example microservice ecommerce patterns (outbox, saga, Kafka, AI and observability): https://github.com/eaaslan/springboot-ecommerce
- Kafka event retry / dead-letter handling: https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html
- Razorpay Orders API and signature requirements: https://github.com/razorpay/markdown-docs/blob/master/api/orders/create.md and https://tfs.np.razorpay.in/docs/payments/third-party-validation/standard-integration
- Gemini generateContent API overview: https://ai.google.dev/gemini-api/docs/generate-content

## Storefront design references

The customer UI was informed by open-source commerce storefront patterns: Saleor's Storefront (product detail, category/collection browsing, cart and responsive navigation) and a React/Next.js e-commerce example (catalogue search, category filtering, stock feedback and cart quantity controls). ShopSphere keeps its existing React + Vite + Spring microservices stack; no third-party storefront source code was copied into this project.

- https://github.com/saleor/storefront
- https://github.com/sheelasaivenkatareddy/Ecommerce

# ShopSphere
### Enterprise E-Commerce & Order Management Platform

ShopSphere is a backend-first e-commerce platform built with **Java 21, Spring Boot, MySQL, Redis, and Apache Kafka**. It uses a service-oriented architecture to separate identity, catalogue and inventory, order orchestration, and payment workflows.

The project demonstrates practical backend engineering: authentication and authorization, transactional data handling, asynchronous messaging, idempotent event processing, payment-provider verification, and failure recovery.

> **Project status:** Active development. Phase 1 (security and payment reliability) is in progress. This repository is an evolving portfolio project, not a production-certified or fully launched commerce platform. See [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md) for current scope and completion criteria.

**Repository:** [github.com/itspro666/ShopSphere](https://github.com/itspro666/ShopSphere)

---

## At a glance

| Area | Technology / responsibility |
|---|---|
| Backend | Java 21, Spring Boot 3, Maven |
| Security | Spring Security, JWT, BCrypt, OTP workflows, OAuth2/OIDC |
| Data | MySQL 8, Spring Data JPA, Hibernate, Flyway |
| Distributed workflows | Apache Kafka, transactional outbox, event deduplication |
| Caching and coordination | Redis |
| Payments | Razorpay integration (test-mode configuration); local mock provider |
| Frontend | React, TypeScript, Vite |
| Edge and operations | Nginx API gateway, Docker Compose, Prometheus, Grafana |

## Architecture

```text
                 React / API clients
                         |
                  Nginx API Gateway
                         |
       +-----------------+------------------+
       |                 |                  |
  User Service     Product Service     Order Service
  Identity/JWT     Catalogue/Stock     Cart/Checkout
       |                 |                  |
    User DB          Product DB           Order DB
       |                 |                  |
       +-----------------+------------------+
                         |
                  Kafka event stream
                         |
                  Payment Service
                Payments/Notifications
                         |
                    Payment DB

       Redis: cache, cart, rate limits and coordination
       common: shared security, event and outbox components
```

The repository contains four deployable Spring Boot services and a shared `common` library:

- **User Service** — registration and login, email/phone verification, password recovery, OAuth2/OIDC identity integration, JWT issuance, and administrator security controls.
- **Product Service** — product catalogue, search, administration, inventory reservation/release, and a catalogue-grounded AI shopping assistant with a local fallback.
- **Order Service** — cart and checkout coordination, server-side pricing, order lifecycle, idempotency, and saga orchestration.
- **Payment Service** — Razorpay order integration, server-side payment verification, signed webhook processing, payment state handling, refund workflow foundations, and order notifications.
- **Common** — shared JWT support, versioned event envelopes, transactional outbox publishing, and processed-event deduplication.

Each service owns its application code and Flyway migration history. The local Compose environment uses separate service schemas within a MySQL deployment; this is a development topology, not a claim of four independent production database clusters.

## Engineering highlights

- **Event-driven order orchestration:** order, inventory, and payment services coordinate through Kafka events rather than relying on one cross-service database transaction.
- **Transactional outbox:** business state changes and outgoing event records are persisted together, with asynchronous publication and consumer-side deduplication.
- **Versioned event contracts:** event envelopes carry schema version 1; consumers reject explicitly unsupported versions while retaining compatibility with older events that omit the version.
- **Idempotent workflows:** checkout requests and event consumers use deduplication and coordination safeguards to reduce duplicate side effects.
- **Server-authoritative payments:** client callbacks do not decide payment success; the backend validates provider signatures and checks provider payment status, amount, currency, and order association.
- **Failure compensation:** the payment/order workflow includes handling for late payment success after order cancellation, with a refund-request path rather than reopening a cancelled order.
- **Security controls:** JWT session-version invalidation, OTP expiry and attempt controls, OAuth identity validation, administrator MFA foundations, and authentication abuse protection are represented in the implementation.
- **Operational documentation:** payment lifecycle, recovery, network security, WhatsApp verification, and administrator MFA rollout notes are maintained under `docs/`.

## Repository layout

```text
common/          Shared security, event contracts and outbox
user-service/    Identity, authentication and user management
product-service/ Catalogue, AI assistant and inventory
order-service/   Cart, checkout and order orchestration
payment-service/ Payment provider and notification workflows
frontend/        React + TypeScript storefront
gateway/         Nginx routing and edge configuration
database/        Database assets
observability/   Prometheus and Grafana configuration
docs/            Architecture, operations and interview references
scripts/         Development and maintenance scripts
```

## Local development

### Prerequisites

- JDK 21
- Maven 3.9+
- Docker Desktop with Docker Compose v2
- Node.js/npm for frontend development

### Configuration

1. Clone the repository and create a private local `.env` file from `.env.example`.
2. Replace all development-only values with locally generated credentials. Never commit `.env`, provider credentials, signing keys, or personal data.
3. Use the mock payment provider only for local workflow development. It simulates a payment and does not move money.
4. Configure external services (SMTP, SMS, OAuth providers, Razorpay, or Gemini) only if you intend to exercise those integrations.

### Start the platform

From the repository root:

```powershell
docker compose up --build -d
docker compose ps
```

Service and gateway configuration is defined in `docker-compose.yml`. Check that file and each service's `application.yml` for current ports and health endpoints before running local clients. API documentation is exposed by the services where configured.

To build the Java modules locally when you are ready to validate the current branch:

```powershell
mvn clean verify
```

Frontend setup and scripts are documented in [frontend/README.md](frontend/README.md), if present.

> Build, test, provider sandbox, and end-to-end verification are separate activities. Do not infer that a feature is verified merely because its source code or tests exist. Current verification status is recorded in [VERIFICATION.md](VERIFICATION.md) and the implementation roadmap.

## Interview preparation

- [Project interview guide](docs/INTERVIEW_GUIDE.md) — architecture walkthrough, key engineering decisions, sample explanation, and honest limitations.
- [Resume-ready project entry](docs/RESUME_PROJECT_ENTRY.md) — concise experience/project wording for a Java Backend Developer resume.
- [Payment lifecycle](docs/operations/PAYMENT_LIFECYCLE.md) — order, payment, webhook, and refund state flow.
- [Session lifecycle](docs/security/SESSION_LIFECYCLE.md) — JWT expiry, Redis token-version revocation, and durability requirements.
- [Endpoint authorization matrix](docs/security/ENDPOINT_AUTHORIZATION_MATRIX.md) — source-reviewed public, authenticated, and ADMIN route boundaries across services.
- [Administrator MFA key rotation](docs/security/ADMIN_MFA_KEY_ROTATION.md) — versioned AES-GCM keyring configuration, rotation, and key-retirement gates.
- [Implementation roadmap](IMPLEMENTATION_ROADMAP.md) — active phases, remaining work, and acceptance criteria.

## Current scope and limitations

ShopSphere is still being developed. In particular:

- Phase 1 security and payment reliability work has not been declared complete.
- Browser checkout and the full customer purchase experience should not be represented as launch-ready until the remaining frontend/API integration is completed and verified.
- Razorpay requires merchant test credentials and webhook configuration; the mock provider is simulation-only.
- Production deployment still requires environment-specific secrets, TLS, managed infrastructure, backup/recovery, monitoring, provider onboarding, and security review.
- Automated test source exists, but test/build results must be checked against the current branch and recorded verification evidence before making claims about passing status.

The goal is to demonstrate sound engineering decisions and a realistic path from a working backend foundation toward a complete commerce application—without overstating production readiness.

---

## Author

**Md Faijan Ali**  
B.Tech — Computer Science and Engineering (Artificial Intelligence & Machine Learning)


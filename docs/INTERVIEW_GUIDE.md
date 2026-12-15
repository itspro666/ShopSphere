# ShopSphere — Interview Guide

This guide is intended to help explain the repository accurately in a technical interview. It describes the architecture and engineering choices represented in the current source. It is not a substitute for running the application and validating the latest branch.

## 1. 60-second project introduction

“ShopSphere is a backend-first e-commerce and order-management platform that I am building with Java 21 and Spring Boot. I separated the backend into User, Product, Order, and Payment services. MySQL stores each service's data, Redis supports caching and coordination, and Kafka handles asynchronous communication between services. The project focuses on backend concerns such as secure authentication, inventory reservation, idempotent checkout, reliable event delivery, and server-side payment verification. I am currently hardening the security and payment workflows before calling the platform complete.”

## 2. Architecture walkthrough

### Services

| Component | Responsibility | Key interview topics |
|---|---|---|
| User Service | Registration, authentication, verification, identity and admin security | JWT, BCrypt, OTP lifecycle, OAuth2/OIDC, MFA |
| Product Service | Catalogue, search, product administration and inventory | JPA, transactions, stock reservation, Redis cache |
| Order Service | Cart, checkout, order state and orchestration | Idempotency, saga pattern, server-side pricing |
| Payment Service | Payment provider integration, verification, webhooks and notifications | HMAC/signature verification, state transitions, refunds |
| Common module | Shared JWT, event envelope, outbox and deduplication support | Shared contracts, schema evolution |
| Nginx gateway | Routes client requests to backend services | Reverse proxy, routing, edge rate limits |
| React storefront | Customer-facing catalogue and shopping interface | React, TypeScript, API integration |

### Why use services?

The boundaries reflect separate business responsibilities and data ownership. A product inventory change should not require the Order Service to write directly to the Product database. Services communicate through defined APIs or Kafka events, which reduces direct database coupling.

For a real production deployment, each service would need independently managed infrastructure, deployment policies, observability, and operational ownership. The current local Compose setup is a development environment and uses one MySQL deployment with separate schemas.

## 3. Important workflows

### A. Registration and authentication

1. A user submits registration details.
2. Email verification is handled through a purpose-specific OTP flow.
3. Passwords are stored using BCrypt rather than plaintext.
4. On successful authentication, the User Service issues a signed JWT.
5. Other services use shared JWT verification components to authenticate protected requests.
6. Password reset/change invalidates older sessions through a token-version mechanism.

Interview concepts: authentication vs authorization, password hashing vs encryption, JWT claims and expiry, OTP hashing/expiry/attempt limits, and token revocation trade-offs. See [Session Lifecycle](security/SESSION_LIFECYCLE.md) for the token-version design, Redis durability contract, and operational acceptance checks.

### B. Order and inventory saga

1. Order Service accepts a checkout request and records the order.
2. The order and its outgoing event are persisted together using the transactional outbox.
3. Product Service consumes the order event and reserves inventory.
4. Product Service publishes an inventory result.
5. Order Service advances the order based on that result and requests payment or authorizes COD.
6. Failure paths cancel the order and release reserved inventory where applicable.

This is a saga-style workflow: multiple services coordinate through events and compensating actions rather than one distributed database transaction.

### C. Payment verification

1. Payment Service creates a provider order for an online payment.
2. The browser submits checkout details to the backend.
3. The backend validates the provider signature and fetches the provider-side payment details.
4. The backend checks the payment status, amount, currency, and provider-order association before accepting success.
5. Signed webhooks are verified and deduplicated; duplicate or out-of-order events are handled through guarded state transitions.

A client-side “success” message is never sufficient evidence that money was captured.

### D. Late payment success and refunds

A payment can be captured after an order has already been cancelled or expired. The intended behavior is not to reopen the cancelled order. The system records a compensation/refund request and processes it through the payment workflow. Refund provider operations require idempotency and reconciliation.

Read alongside this section: [Payment Lifecycle](operations/PAYMENT_LIFECYCLE.md) and [Payment Recovery Runbook](operations/PAYMENT_RECOVERY_RUNBOOK.md).

## 4. Engineering decisions worth discussing

### Transactional outbox

**Problem:** A service can commit a database change and crash before publishing the corresponding Kafka event.

**Approach:** Persist the business change and an outbox record in the same database transaction. A relay publishes pending outbox records. This avoids the basic dual-write gap.

**Trade-off:** Outbox publication is at-least-once, not exactly-once. Consumers must be idempotent. The current relay's operational behavior and lock duration remain part of the reliability review.

### Consumer idempotency

**Problem:** Kafka can redeliver messages, for example after a consumer crashes after processing but before its offset is committed.

**Approach:** Consumers persist processed event IDs alongside their business state changes. Duplicate events are recognized and do not repeat the business mutation.

### Event schema versioning

Event envelopes include a schema version. The current contract is version 1. Events that omit the field are treated as legacy version 1 for compatibility; explicitly unsupported versions are rejected before consumer side effects.

### Checkout coordination

Checkout creation uses an order-scoped Redis lease to reduce concurrent provider-order creation for the same order. The lease is token-checked on release so one request cannot release another request's lease.

### Payment trust boundary

The backend is authoritative for payment state. Provider secrets stay server-side. Webhook signatures and payment details are validated before state changes.

### Authentication abuse protection

The User Service applies rate-limiting controls and uses trusted proxy client-IP information only when explicitly configured for the intended ingress path. Untrusted forwarded headers should not be treated as identity.

## 5. Questions an interviewer may ask

**Q: Why did you choose Kafka?**  
A: Order, inventory, and payment workflows cross service boundaries. Kafka lets services react asynchronously to business events without sharing database tables or requiring every service to be available during the originating request.

**Q: Does Kafka guarantee exactly-once business processing?**  
A: No. The application uses at-least-once publication with consumer-side event deduplication. Exactly-once business behavior across independent databases and external providers is not claimed.

**Q: What is the transactional outbox pattern?**  
A: It stores the business update and the event-to-publish in one local database transaction. A separate relay publishes the event later, avoiding a database/broker dual-write inconsistency.

**Q: Why is idempotency needed in checkout?**  
A: Users and clients may retry requests after timeouts. An idempotency key helps ensure the same logical checkout request does not create multiple orders or duplicate side effects.

**Q: How do you prevent fake payment success?**  
A: The client cannot set a payment to successful. The backend verifies the checkout signature and checks the provider's payment status and transaction details. Webhooks are also authenticated and deduplicated.

**Q: What happens if payment succeeds after an order is cancelled?**  
A: The cancelled order is not reopened. The payment workflow records a refund/compensation request and follows the refund lifecycle.

**Q: Why Redis in addition to MySQL?**  
A: Redis is used for short-lived or coordination-oriented data such as cache entries, cart data, rate-limit counters, and checkout leases. MySQL remains the durable source of truth for business records.

**Q: Is the project production-ready?**  
A: No. It is an active portfolio project with production-oriented design work. Production readiness requires completing the roadmap, running the full test/build and integration suite, validating provider sandbox flows, and completing deployment, security, backup, and operational reviews.

## 6. Be transparent about current limitations

- Phase 1 is still marked **IN PROGRESS** in the roadmap.
- The complete customer browser checkout experience is not yet a finished, verified end-to-end flow.
- External integrations require valid provider credentials and sandbox configuration.
- The local Docker Compose topology is for development; it is not a production infrastructure design.
- Source-level implementation and test source do not prove runtime correctness. Use the current [VERIFICATION.md](../VERIFICATION.md) and roadmap for actual evidence.
- Do not claim performance numbers, user counts, uptime, cloud deployment, or successful live payments unless you personally measure and verify them.

## 7. Before the interview

1. Read the root README and this guide.
2. Review the order/payment sequence in the payment lifecycle document.
3. Be ready to explain one difficult issue you solved: the transactional outbox, duplicate event handling, late payment compensation, or session invalidation.
4. Open the actual source files and explain the code path rather than relying only on diagrams.
5. If you plan to demo the app, first build and run the current branch locally, verify the demo data, and use only mock or provider test-mode payments.

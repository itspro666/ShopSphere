# ShopSphere — Implementation Roadmap

> **Purpose:** This is the canonical, persistent implementation plan for ShopSphere. Every future coding agent must read this file before changing the project, continue from the first incomplete phase, and update the checkboxes and phase status in the same change set as the implementation.
>
> **Project:** Enterprise E-Commerce & Order Management Platform  
> **Stack:** Java 21, Spring Boot, MySQL, Redis, Kafka, Spring Security/JWT, React + TypeScript, Docker, Nginx, Prometheus/Grafana.  
> **Last roadmap baseline:** 2026-12-09  
 > **Current overall status:** IN PROGRESS — Phase 1 implementation has started; no phase is complete.

---

## 1. How future agents must use this roadmap

1. Read this file completely before starting work.
2. Inspect the current repository branch, commit, working tree, relevant source files, existing tests, migrations, and current architecture. Do not assume the repository still matches this roadmap's baseline.
3. Start with the **lowest-numbered phase that is not COMPLETED**. Do not skip ahead unless a dependency makes that necessary; document the reason.
4. Preserve existing working features, API contracts, data integrity, and service boundaries. Prefer incremental, backward-compatible changes.
5. Do not rewrite a service or introduce a new framework merely for convenience. Follow existing naming, package, error-handling, logging, security, and migration conventions.
6. Before editing, identify affected services, APIs, events, database tables, frontend screens, and deployment configuration. Make a concise implementation plan.
7. Add or update automated tests for changed behavior. Never claim tests, builds, scans, or manual verification passed unless they were actually run and their output was observed.
8. Update this roadmap as work progresses:
   - Mark an individual task `[x]` only when its implementation and its acceptance evidence are complete.
   - Mark a phase **COMPLETED** only when every required task and its exit criteria are satisfied.
   - If partially implemented, keep the phase **IN PROGRESS** and leave unfinished tasks unchecked.
   - Record commit/PR references, migrations, API changes, and verification results in the phase's Evidence / Notes section.
9. Do not mark work complete merely because code was written. Completion requires appropriate verification and review.
10. Never read, print, expose, copy, or modify the contents of any `.env` file. Use environment-variable names and documented configuration contracts only. Do not place secrets in source, logs, tests, commits, or this roadmap.
11. Do not manually trigger GitHub Actions or other CI workflows unless the user explicitly authorizes it. A normal push/PR may trigger repository-configured automatic workflows; do not initiate a workflow-dispatch action.
12. Avoid destructive database operations. Use forward-only Flyway migrations; do not rewrite already-applied migrations. Preserve historical order/payment records and audit trails.
13. If the current implementation differs from this plan, inspect and reconcile the difference before coding. This roadmap describes target work, not permission to duplicate an existing feature.
14. Work phase-by-phase and report: what changed, files/services affected, migrations, tests actually run (or explicitly not run), known risks, and the next unchecked task.

### Status legend

- `NOT STARTED` — no implementation work has been accepted for the phase.
- `IN PROGRESS` — work has begun but the phase exit criteria are not all satisfied.
- `BLOCKED` — work cannot safely proceed; record the exact blocker and required decision.
- `COMPLETED` — all required tasks and exit criteria are satisfied and evidence is recorded.
- `DEFERRED` — explicitly postponed by the project owner; record the reason. A deferred phase is not completed.

---

## 2. Current baseline and known gaps

This baseline was derived from the initial repository review. Agents must re-check each item against the current code before implementation.

### Existing capabilities observed
- User service supports registration/email OTP, login, password reset, optional phone verification, Google/Facebook OAuth2, and admin bootstrap.
- Product service supports catalogue/search, categories, product administration, soft deletion/audit, CSV import, product media, inventory reservations/expiry, and a Gemini-backed assistant with a local fallback.
- Order service supports Redis-backed cart, checkout, order history/details, cancellation, idempotency, and event-driven order/payment coordination.
- Payment service contains Razorpay provider/signature/webhook integration.
- Common module contains JWT utilities, event envelopes/topics, transactional outbox, and processed-event deduplication.
- React frontend contains customer auth/catalogue/cart/checkout/order screens and a product-admin area.
- Docker Compose, Nginx gateway, Prometheus/Grafana foundations are present.

### Gaps / risks identified for planned work
- Customer checkout now includes COD and provider-gated Razorpay handoff with backend verification. Saved-address management, invoice delivery, and complete customer-facing recovery/confirmation flows remain incomplete.
- Late payment success after cancellation now has a durable refund-request/compensation path, with provider refund execution and reconciliation workflows. Provider acceptance, cross-service concurrency, and production operations still require verification.
- Password reset/change now increments a Redis-backed token version checked by shared JWT validation. Redis durability, outage/recovery, and cross-service runtime acceptance remain open.
- The shared outbox now includes persisted retry scheduling and dead-letter handling, and aggregate ordering safeguards. Publication remains at-least-once; broker acknowledgement/DB commit failure windows and runtime multi-instance behavior remain acceptance items.
- Read-only admin order queue/detail with status/payment filters, inventory health/low-stock visibility, and basic catalogue dashboard metrics now exist. Fulfilment mutations, stock adjustments/audit history, customer administration, sales analytics, and settings remain incomplete.
- Catalogue search needs bounded pagination and richer indexed filters/search fields.
- Customer saved-address management, wishlist, reviews, coupons, shipment tracking, returns, and customer-facing notification preferences/center remain incomplete. Backend refund lifecycle and durable notification-outbox foundations exist, but they do not complete the customer-facing post-purchase experience.
- AI shopping assistant lacks a complete customer-facing experience.
- Automated CI now runs Maven verification with Docker-backed integration/security tests plus frontend dependency installation/audit, lint, and production build. API contract coverage, migration upgrade-path validation, broader security scanning, and production acceptance remain open.
- Production deployment, observability, backup/recovery and security automation need hardening.
- Repository contains backup/diagnostic artifacts that require careful review before cleanup.

---

# 3. Phased implementation plan

## Phase 1 — Security and Payment Reliability

**Status: IN PROGRESS**  
**Priority: P0 — begin here**  
**Goal:** Make identity/session security and payment/order lifecycle behavior reliable before expanding customer-facing commerce features.

### 1A. Authentication and session security
- [x] Re-inspect JWT issuance, validation, claims, expiry, and all protected endpoints.
- [ ] Design and implement session invalidation after password reset and password change (for example token-version/session-version strategy or an equivalent architecture-compatible mechanism).
- [ ] Ensure invalidated credentials are rejected consistently by every service/gateway that validates tokens.
- [ ] Review refresh-token requirements. If refresh tokens are introduced, use rotation, reuse detection, secure storage, expiry, and revocation; do not add refresh tokens without documenting the lifecycle.
- [ ] Add login abuse protection: rate limiting / throttling, bounded failed attempts, safe account recovery, and non-enumerating error responses.
- [ ] Review admin authentication and add a practical MFA path if compatible with the existing identity model.
- [x] Verify role/authority enforcement server-side for every administrative operation; frontend route guards are not authorization.
- [ ] Review CORS, cookie/session handling (if applicable), password policy, OTP attempt limits, OTP expiry, resend cooldown, and one-time consumption.
- [ ] Ensure secrets are provided only through environment/secret management and never logged. Do not inspect `.env` contents.

### 1B. Payment lifecycle correctness
- [ ] Map and document the full payment lifecycle: initiation, provider order creation, pending, success, failure, cancellation, timeout, duplicate callback, webhook, refund, and reconciliation.
- [ ] Review Razorpay order creation and payment verification end-to-end; verify amount, currency, order ownership, provider order ID, signature, and idempotency on the backend.
- [ ] Ensure the browser/client can never mark a payment successful without server-side provider verification.
- [ ] Make webhook processing authenticated, idempotent, replay-safe, and tolerant of duplicate/out-of-order delivery.
- [ ] Define and implement behavior for payment success arriving after order cancellation or expiry. Do not reopen a cancelled order; initiate or record a refund/compensation workflow.
- [ ] Add refund state tracking, provider refund request/response handling, idempotency, retry policy, and audit history.
- [ ] Add reconciliation for payments stuck in pending/unknown states and mismatches between provider and local records.
- [ ] Ensure COD and online payment paths share consistent order/payment state rules.
- [ ] Review payment amount calculations, rounding, currency handling, and immutable order-price snapshots.
- [ ] Add operationally useful payment failure reasons without leaking provider secrets or sensitive data.

### 1C. Order/payment event consistency
- [ ] Review all order, inventory, payment, cancellation, and refund event contracts and consumers.
- [ ] Verify event IDs, correlation IDs, aggregate IDs, schema/version handling, and deduplication.
- [ ] Make every consumer safe under duplicate delivery and retry.
- [ ] Define compensation behavior for partial saga failures and late events.
- [ ] Ensure state transitions are explicit and invalid transitions are rejected.
- [ ] Add integration tests for success, failure, duplicate events, out-of-order events, cancellation races, and refund compensation.

### Phase 1 exit criteria
- [ ] Password reset/change invalidates prior sessions according to the documented policy.
- [ ] Admin authorization is enforced on the backend and sensitive admin paths are reviewed.
- [ ] Payment verification is server-authoritative and webhook handling is idempotent.
- [ ] Late-success-after-cancellation has a durable refund/compensation path.
- [ ] Order/payment state transitions and event retries are safe and auditable.
- [ ] Automated tests cover critical authentication, payment, webhook, and saga edge cases.
- [ ] Security/payment design and operational recovery notes are documented.

**Evidence / Notes:**
- Event contract versioning: new outbox events now include `schemaVersion: 1`; the shared `EventEnvelope` defaults missing versions to 1 for compatibility with already-persisted/in-flight messages, and all four Kafka consumers reject explicitly unsupported versions before event claims or side effects. A five-argument constructor preserves source compatibility for internal callers. Added unexecuted regression coverage for unknown-version rejection and legacy missing-version defaulting. This is a source-level implementation only; compatibility rollout and consumer integration verification remain pending.

- Added source-level payment webhook regression cases for valid capture, capture arriving after a previously processed failure, and a delayed failure arriving after capture. These test sources are not executed by instruction. During this review, a literal escaped newline was found in the payment event listener's amount validation expression and corrected to a real source newline; no build was run, so compilation remains unverified.

- Added `docs/operations/PAYMENT_LIFECYCLE.md` as the source-level end-to-end map for online Razorpay checkout, COD, payment/refund state machines, webhook behavior, inventory expiry, late-capture compensation, idempotency, event ordering, and operational recovery. It documents the version-1 event envelope and the remaining compatibility-rollout and runtime-verification boundaries. This satisfies the documentation artifact for the lifecycle mapping task only; code review, provider sandbox/integration verification, and all Phase 1 exit criteria remain open.
  
- Started JWT session-version revocation using shared Redis state. Newly issued access tokens carry a token-version claim; all services using the shared JWT verifier reject tokens whose version is stale. Password reset and password change increment the user's version, invalidating previously issued access tokens. Redis errors fail closed.  
- Added focused unit tests for token acceptance, revocation, re-issuance, and Redis unavailability. **Tests have not yet been run**, so the related checklist item remains unchecked.  
- No database migration is required for this Redis-backed approach. A missing Redis version key represents version 0 for tokens that carry the `ver` claim; JWTs missing the `ver` claim are rejected, so pre-version tokens require reauthentication. The optional legacy `adminMfa` claim remains false when absent.  
- Commit `6351c04098662b0119d4c45edae4ca385a43d9a3` hardens the shared verifier: `iat` and `exp` must both be present, expiry must follow issuance, and `ver` must be a non-negative exact integer representable as a Java `long`. Regression tests cover fractional versions and missing/inconsistent timestamps. Automatic GitHub CI [run #48239409861](https://github.com/itspro666/ShopSphere/actions/runs/48239409861) passed Maven verification and frontend install, production audit, lint, and build; deployment configuration validation [run #48239409869](https://github.com/itspro666/ShopSphere/actions/runs/48239409869) passed.
- Remaining acceptance: exercise password reset/change revocation across every running service, Redis restart/persistence, and Redis outage/recovery. Full runtime session-revocation acceptance remains open.
- Implemented late-payment compensation: when Order Service receives PaymentSucceeded for an already-cancelled order, it emits RefundRequested instead of resurrecting the order. Payment Service consumes the request, locks the payment record, verifies that it is captured, and requests a full refund.
- Added refund lifecycle columns through forward-only Flyway migration V2. A deterministic per-order refund idempotency key is persisted and reused on redelivery; provider response identifiers and amount/payment matching are checked before recording the refund as submitted.
- Added Razorpay normal-refund integration using the documented X-Refund-Idempotency header and identical request parameters on retries. The mock provider returns a development-only simulated refund. Reference: https://razorpay.com/docs/api/refunds/normal-refunds-idempotent/
- Added refund webhook handling for Razorpay `refund.created`, `refund.processed`, and `refund.failed`. The endpoint now requires Razorpay's event-ID header; the ID is namespaced and persisted through the existing processed-event table for duplicate delivery protection. Refund updates validate payment ID, refund ID, amount, currency, and provider status.
- Payment webhook follow-up: both `payment.captured` and `payment.failed` now validate the persisted exact minor-unit amount, currency, and expected provider status before changing payment state. Added focused failed-webhook regression test source for the valid path and mismatched amount/currency/status cases; it has not been run.
- Refund state transitions are guarded against mismatched refund IDs and out-of-order downgrade from PROCESSED to SUBMITTED/FAILED. At this initial increment, a failed refund was recorded for manual reconciliation and replacement attempts were deferred. A later increment added explicit ADMIN retry only after provider-confirmed terminal FAILED, plus uncertain-attempt resume using the original persisted idempotency key.
- Added domain tests for valid refund transitions, invalid state, duplicate submission, mismatched refund ID, and out-of-order webhook state. Tests have **not** been run.
- Refund status distinguishes provider submission from final processing. Production webhook subscription must include `refund.created`, `refund.processed`, and `refund.failed`. The operational payment/refund recovery runbook has since been added; provider integration and concurrency tests remain pending. No tests or GitHub Actions were run.
- Added an initial ADMIN-only payment-service refund operations API: GET `/api/admin/refunds` lists the latest 100 PENDING/SUBMITTED/FAILED refund cases without exposing customer email or provider credentials; POST `/api/admin/refunds/{orderId}/reconcile` fetches a recorded Razorpay refund by ID and validates refund ID, payment ID, amount, and currency before reconciling local state. This reconciliation endpoint does not create replacement attempts when the original outcome is uncertain. Later increments added separate ADMIN retry/resume operations, including receipt-based lookup and reuse of the original idempotency key for uncertain attempts.
- Added provider refund lookup contract and Razorpay `GET /v1/refunds/{id}` implementation. Mock provider explicitly reports that provider reconciliation is unsupported. Added domain tests for authoritative reconciliation transitions; tests have **not** been run. Razorpay reference: https://razorpay.com/docs/api/refunds/ (fetch refund with ID and refund status semantics).  
- Added Redis-backed per-source throttling to public authentication endpoints: login is limited to 20 requests per 5-minute window; registration, password-reset, and phone OTP requests are limited to 10 per hour. The counter increment and expiry are atomic in Redis Lua; source addresses are SHA-256 hashed before use as Redis key material. Forwarded IP headers are intentionally not trusted without a configured trusted-proxy contract. Requests fail closed with HTTP 503 if Redis returns no counter or throws a data-access error and return 429 with Retry-After when the limit is exceeded. This is per-source protection, not per-account lockout; OTP verification retains its existing five-attempt challenge cap.
- Added focused interceptor tests for within-limit requests, over-limit responses, Redis failure, OTP throttling, and excluded verification endpoints. Tests have **not** been run.
- Backend admin authorization review: the product administration controller's create/update/status/permanent-delete/audit/summary/low-stock/import endpoints carry @PreAuthorize("hasRole('ADMIN')"); the corresponding AdminCatalogService public operations now enforce the same role at the service layer. Payment admin endpoints are protected at HTTP and service layers. Order service exposes no separate admin controller in the current source tree. This is a source review only, not runtime authorization verification.
- Refund provider submission, refund reconciliation, and refund webhook adoption now bind the provider refund ID to the persisted per-attempt receipt (`r-` + idempotency key). Missing/blank keys and mismatched receipts fail closed; uncertain resume preserves the same key/receipt, while a confirmed-failure retry creates a new attempt pair.
- Added `PaymentServiceRefundWebhookTest` coverage for matching, missing, and mismatched receipts and the already-recorded provider-ID path. Tests have not been run.
- Proxy/rate-limit review: the user-service throttle deliberately uses the socket peer address and ignores forwarded headers. The current gateway forwards `X-Real-IP`/`X-Forwarded-For`, but no explicit trusted-proxy address contract is configured in the user service. In a reverse-proxy deployment, traffic may therefore share the gateway's rate-limit bucket. Do not trust forwarded headers until the ingress peer is allowlisted and the gateway is the only route to the service; production proxy contract remains open.
- GitHub's automatic push and pull-request `verify` runs on commit `f53b854015a5305c5c4be97db7d51c35bd68a44b` both failed within seconds. The job-log endpoint returned BlobNotFound and no step details were available, so the cause is unknown. No workflow was manually dispatched or rerun; local verification remains pending.
- Added an admin-only refund reconciliation API: GET `/api/admin/payments/refunds` lists up to 100 recent PENDING/SUBMITTED/FAILED refund cases; POST `/api/admin/payments/refunds/{orderId}/reconcile` fetches the recorded refund from the provider, validates refund ID, payment ID, amount, and currency, then applies monotonic provider state to the local record.
- Added a forward-only V3 migration and audit entity/repository recording reconciliation actor, action, prior/resulting refund IDs, and prior/resulting statuses. Admin enforcement is applied at the service layer with `@PreAuthorize("hasRole('ADMIN')")`.
- Added a durable refund execution coordinator using independent committed transactions: it persists the refund attempt/idempotency key before calling the provider, performs the provider request outside the database transaction, and records the provider result in a separate transaction. Late-payment compensation now uses this coordinator.
- Added ADMIN-only manual retry and uncertain-attempt resume endpoints. Retry first fetches and validates the existing provider refund and only creates a new idempotency key after the provider currently confirms terminal FAILED. Resume reuses the already-persisted idempotency key for uncertain PENDING attempts.
- Each retry request and provider submission is written to the refund audit table. Historical refund IDs are checked so delayed webhooks from superseded failed attempts cannot attach to a newer pending attempt. The refund.created webhook also upgrades the state when Razorpay reports it as already processed.
- Refund reconciliation now performs provider lookup outside the database transaction/row lock, then re-locks and confirms the refund ID has not changed before persisting the provider state and audit record.
- Refund audit history now retains each attempt's idempotency key through a forward-only V4 migration. Request, resume, retry, reconciliation, and provider submission outcomes are audited.
- Late-refund provider calls explicitly suspend the Kafka listener transaction. The refund attempt key is committed first; the network call occurs with no database transaction open; the provider response is persisted in a new transaction.
- A terminal FAILED late-refund event no longer causes endless Kafka redelivery. A retry remains an explicit ADMIN action.
- Payment webhook ordering now permits a signed, amount/currency/order-validated captured event to recover a local FAILED payment state. The order saga then confirms or compensates according to the current order state.
- JWT session revocation now rejects a null/unconfirmed Redis increment result. Added a focused test for this failure case (not run).
- Added ADMIN-only payment reconciliation for stuck PENDING/FAILED Razorpay payments. It retrieves all provider payment attempts for the provider order, requires exactly one captured attempt matching payment ID/order ID/amount/currency, and only then updates the local payment and emits PaymentSucceeded through the outbox.
- Ambiguous cases (multiple captures, mismatched amount/currency/order, missing captured payment) are not guessed or silently mutated; they are surfaced for manual provider investigation. Payment reconciliation actions have a dedicated V5 audit table.
- Added bounded Razorpay HTTP connect/read timeouts (3s/10s) so provider calls cannot wait indefinitely.
- Provider refund requests now carry the payment currency through the provider abstraction so mock and live-provider responses are checked against the same currency contract. Payment-attempt reconciliation rejects empty/invalid provider responses and refuses a full 100-item page rather than assuming it is exhaustive.
- Added an ADMIN-only refund audit history endpoint and persisted idempotency keys for each refund attempt using V4.
- Registration now uses a generic response for an already-registered email to reduce account enumeration; added a focused test (not run).
- Historical status note superseded by the **Admin MFA security implementation** section below. The source MFA flow and key policy have since been authored; versioned key rotation, authenticator replacement, operator-assisted recovery, and deployment verification remain open. Trusted-proxy configuration and CORS deployment policy also remain to be verified.
- No tests or GitHub Actions have been run. All verification is intentionally deferred to the user's local Git checkout after feature implementation is complete.
- Added tests for provider reconciliation transitions, stale-state protection, unknown provider status, and explicit retry guard conditions. Tests have **not** been run.
- Implementation branch: `feature/phase-1-security-payment-reliability`. Record the resulting PR/commit and actual verification results here after review.


### OAuth callback identity normalization (2026-11-29)
- The OAuth success handler now rejects absent, blank, or non-String email attributes and normalizes valid email identifiers with `Locale.ROOT`, avoiding host-default-locale-dependent account lookup.
- Source-only commit: `717dd06170ed9fe6a3f7fe09d8f1e4f3029d222d`. No test/build/provider verification was run; all OAuth callback acceptance checks remain pending.

- Authentication abuse-control proxy identity follow-up: the User Service now uses the Cloudflare visitor IP for its Redis login/OTP buckets only when the explicit AUTH_RATE_LIMIT_TRUST_CLOUDFLARE_IP setting is enabled. The Docker Compose topology enables it because the dedicated gateway_user network contains only the gateway and User Service; the gateway explicitly preserves CF-Connecting-IP. The application validates the value as an IP literal, rejects malformed non-empty trusted headers, and otherwise falls back to the socket peer. The setting defaults to false outside the documented topology. This closes the shared-gateway-IP bucket issue without trusting arbitrary forwarded headers globally. Tests were added but not executed. No migration or API contract change; deployment topology/header overwrite and Nginx behavior remain verification gates.

---

## Phase 2 — Complete Customer Checkout and Purchase Experience

**Status: IN PROGRESS**  
**Priority: P1**  
**Goal:** Deliver a complete and trustworthy customer purchase flow using the hardened payment foundation from Phase 1.

### Tasks
- [ ] Integrate Razorpay checkout in the React frontend using backend-created payment/order data.
- [ ] Implement clear payment-pending, processing, success, failure, cancellation, retry, and timeout screens.
- [ ] Never trust client-side payment success; refresh order/payment state from the backend.
- [ ] Support COD and online payment with explicit availability rules.
- [ ] Add checkout review of items, quantities, discounts, taxes, shipping, final amount, address, and payment method.
- [ ] Implement saved delivery addresses with create, edit, select-default, and delete/archive behavior.
- [ ] Validate address/contact details on both frontend and backend.
- [ ] Keep verified delivery phone requirements enforced server-side.
- [ ] Add order confirmation page and transactional email/notification.
- [ ] Add order detail payment timeline and downloadable/shareable invoice where appropriate.
- [ ] Make checkout resilient to refresh, duplicate submission, network timeout, and repeated clicks.
- [ ] Add accessibility, responsive behavior, and clear user-facing error states.

### Exit criteria
- [ ] A customer can complete COD and online checkout end-to-end.
- [ ] Payment/order status is always confirmed by backend state.
- [ ] Retry and refresh do not create duplicate orders or charges.
- [ ] Saved addresses and verified-contact rules work consistently.
- [ ] Checkout and payment integration tests pass.

**Evidence / Notes:**
- The React checkout now supports COD and a provider-mode-gated Razorpay path. It refreshes the authenticated profile before checkout, enforces the verified delivery-phone requirement, binds the checkout attempt to an idempotency key/fingerprint, receives backend-created provider order details, and submits payment details to the server verification endpoint. Order Service validates checkout options and replays matching idempotent requests. These are source-level findings, not proof of a live provider transaction or full end-to-end acceptance.
- Remaining work includes saved-address CRUD/default selection, complete customer-facing payment recovery and status UX, invoice/confirmation delivery, and accessibility/responsive acceptance. Phase 2 remains IN PROGRESS.

---

## Phase 3 — Admin Order Management and Fulfilment

**Status: IN PROGRESS**  
**Priority: P1**  
**Goal:** Give administrators a complete, auditable order operations workflow.

### Tasks
- [ ] Replace admin order placeholder with searchable, filterable, paginated order list.
- [ ] Add order detail view with customer, address snapshot, line items, totals, payment, inventory, and event timeline.
- [ ] Add guarded order status transitions with server-side authorization and validation.
- [ ] Support fulfilment states (for example confirmed, processing, packed, shipped, delivered) with a documented state machine.
- [ ] Add cancellation handling and refund initiation through Phase 1 lifecycle.
- [ ] Add shipment/carrier/tracking reference management.
- [ ] Add fulfilment notes and auditable admin actions.
- [ ] Add filters for date, status, payment status/method, and order identifier.
- [ ] Prevent modification of historical price/address snapshots.
- [ ] Add admin API, authorization, concurrency, and integration tests.

### Exit criteria
- [ ] Admin can search, inspect, fulfil, cancel, and track orders through valid state transitions.
- [ ] Every privileged action is authorized and audited.
- [ ] Customer order status reflects authoritative backend state.

**Evidence / Notes:**
- Added an ADMIN-protected, paginated read-only order queue with status and payment-method filters, plus a detail view for customer, delivery snapshot, line items, totals, payment method, and failure/cancellation context. The latest regression test verifies the filter parameters reach the service. No fulfilment/status mutation, shipment tracking, notes, or full audit workflow is implemented in this increment. Phase 3 remains IN PROGRESS.

---

## Phase 4 — Inventory Management and Product Operations

**Status: IN PROGRESS**  
**Priority: P1**  
**Goal:** Complete safe stock operations and improve catalogue administration.

### Tasks
- [ ] Replace inventory admin placeholder with stock overview and product-level inventory detail.
- [ ] Add controlled stock adjustment with reason, actor, timestamp, and audit record.
- [ ] Add low-stock thresholds and low-stock views/alerts.
- [ ] Review reservation expiry, release, commit, and concurrent checkout behavior.
- [ ] Ensure stock cannot become negative under concurrent reservations/orders.
- [ ] Add inventory movement history and reconciliation tooling.
- [ ] Add bulk import validation, dry-run/preview, row-level errors, and safe retry semantics.
- [ ] Review product media upload/fetch security, file size/type limits, SSRF controls, and storage lifecycle.
- [ ] Ensure deactivate/archive and permanent-delete behavior remains ADMIN-only, confirmation-gated, audited, and preserves historical order integrity.
- [ ] Add concurrency, import, authorization, and inventory lifecycle tests.

### Exit criteria
- [ ] Admin inventory operations are fully auditable.
- [ ] Reservation/stock lifecycle remains correct under concurrent requests and event retries.
- [ ] Bulk product operations provide safe preview and actionable errors.

**Evidence / Notes:**
- Added a read-only inventory health screen showing total units, low-stock product count, active/inactive product counts, and the Product Service low-stock watchlist. It explicitly does not adjust stock. Stock adjustment with reason/actor, movement history, reconciliation, and safer bulk-import preview/retry remain outstanding. Phase 4 remains IN PROGRESS.

---

## Phase 5 — Customer Management and Account Experience

**Status: NOT STARTED**  
**Priority: P2**  
**Goal:** Complete customer self-service and give authorized admins useful customer support tools.

### Tasks
- [ ] Implement customer profile update with validation and field-level authorization.
- [ ] Implement address book management and default-address behavior if not completed in Phase 2.
- [ ] Add customer order history and account activity view.
- [ ] Add admin customer list with pagination, search, filters, and safe detail view.
- [ ] Add customer account status controls with audit logging and safeguards against accidental lockout.
- [ ] Enforce privacy boundaries: admins must not see passwords, OTP values, access tokens, or secret authentication material.
- [ ] Add data export/deletion request workflow consistent with legal and retention requirements.
- [ ] Add tests for customer ownership, admin authorization, privacy, and account state.

### Exit criteria
- [ ] Customers can maintain their account and addresses safely.
- [ ] Admin customer support tools are paginated, authorized, privacy-conscious, and audited.

**Evidence / Notes:** _Not started._

---

## Phase 6 — Admin Dashboard and Business Analytics

**Status: IN PROGRESS**  
**Priority: P2**  
**Goal:** Provide reliable operational and business visibility.

### Tasks
- [ ] Replace admin dashboard placeholder with real backend-driven KPIs.
- [ ] Add sales/revenue, order volume, average order value, payment success/failure, cancellation/refund, and inventory metrics.
- [ ] Add time-range filters and clearly defined timezone/currency semantics.
- [ ] Add product/category performance and low-stock summaries.
- [ ] Add charts with accessible tables or equivalent non-visual summaries.
- [ ] Ensure analytics aggregate from authoritative data and do not double-count retried events.
- [ ] Restrict sensitive metrics and exports to appropriate roles.
- [ ] Add query/index/performance review and tests for metric calculations.

### Exit criteria
- [ ] Dashboard metrics are correct, explainable, permission-controlled, and performant.
- [ ] KPI definitions and calculation windows are documented.

**Evidence / Notes:**
- The admin dashboard now displays live Product Service catalogue metrics: total products, active products, active categories, and low-stock products. It does not yet provide sales/revenue, order-volume, payment, refund, or time-range analytics. KPI definitions and query/performance review remain outstanding. Phase 6 remains IN PROGRESS.

---

## Phase 7 — Customer Engagement: Wishlist, Reviews, Ratings and Coupons

**Status: NOT STARTED**  
**Priority: P2**  
**Goal:** Add core retention and merchandising capabilities without compromising order and pricing integrity.

### Tasks
- [ ] Implement customer wishlist add/remove/list with ownership and duplicate protection.
- [ ] Implement product reviews and ratings with validation and moderation controls.
- [ ] Define verified-purchase review policy and prevent review spam/abuse.
- [ ] Add review reporting/moderation and audit trail.
- [ ] Implement coupon/promotion model with validity windows, usage limits, customer eligibility, and product/category rules.
- [ ] Calculate discounts server-side and snapshot applied promotion details into the order.
- [ ] Prevent coupon race conditions and repeated redemption.
- [ ] Add product rating summaries and review display with pagination.
- [ ] Add tests for ownership, abuse limits, pricing, concurrency, and redemption lifecycle.

### Exit criteria
- [ ] Wishlist, reviews, moderation, and coupon redemption work end-to-end.
- [ ] Discounts are server-calculated, auditable, and immutable in completed orders.

**Evidence / Notes:** _Not started._

---

## Phase 8 — Customer-Facing AI Shopping Assistant

**Status: NOT STARTED**  
**Priority: P2**  
**Goal:** Expose the existing grounded catalogue assistant as a useful and safe customer shopping experience.

### Tasks
- [ ] Review the existing Gemini/local-fallback assistant contract, prompt boundaries, rate limits, and data flow.
- [ ] Build a customer-facing chat/assistant UI with loading, error, retry, and conversation states.
- [ ] Show grounded product cards and navigable product links for recommendations.
- [ ] Add budget-aware recommendations, product comparison, category discovery, and natural-language filtering.
- [ ] Ensure the assistant only claims facts supported by current catalogue/pricing/availability data.
- [ ] Clearly separate recommendations from confirmed inventory, discounts, delivery dates, and order status.
- [ ] Add rate limits, abuse controls, usage limits, timeouts, and graceful provider fallback.
- [ ] Do not send secrets, unnecessary personal data, or payment details to the model provider.
- [ ] Add prompt-injection resistance and ensure assistant output cannot directly execute privileged actions.
- [ ] Add evaluation tests for grounding, hallucination resistance, privacy, fallback, and failure behavior.

### Exit criteria
- [ ] Customers can use the assistant to discover and compare real catalogue products.
- [ ] Recommendations are grounded, safe, rate-limited, and resilient when the external model is unavailable.

**Evidence / Notes:** _Not started._

---

## Phase 9 — Shipping, Returns, Refunds and Notifications

**Status: NOT STARTED**  
**Priority: P2**  
**Goal:** Complete post-purchase lifecycle and customer communication.

### Tasks
- [ ] Define shipping integration abstraction and provider-neutral shipment model.
- [ ] Add shipment creation, tracking number, carrier, status updates, and webhook ingestion.
- [ ] Add customer shipment tracking timeline.
- [ ] Define return eligibility, return windows, item-level return requests, and reason codes.
- [ ] Add admin return review/approval/rejection workflow.
- [ ] Connect approved returns to inventory disposition and Phase 1 refund lifecycle.
- [ ] Add notification preferences and in-app notification center.
- [ ] Add email notifications for order, payment, shipment, cancellation, return, and refund lifecycle events.
- [ ] Ensure notification delivery is retryable and idempotent; failed notifications must not corrupt order/payment state.
- [ ] Add tests for shipment webhook duplicates, return transitions, refunds, and notification retries.

### Exit criteria
- [ ] Customers can track shipments and request eligible returns.
- [ ] Admins can process returns and refunds with an auditable history.
- [ ] Notifications are reliable, preference-aware, and independent of core transaction success.

**Evidence / Notes:** _Not started._

---

## Phase 10 — Production Readiness, Observability and Release Operations

**Status: IN PROGRESS**  
**Priority: P1 before production release**  
**Goal:** Make the platform deployable, diagnosable, recoverable, and maintainable in a production environment.

### 10A. Build, tests and CI
- [ ] Review current GitHub Actions workflow and preserve existing checks.
- [ ] Add frontend install, lint, type-check, test, and production build jobs.
- [ ] Add backend unit and integration tests using isolated test infrastructure.
- [ ] Add API contract tests and event-schema compatibility checks.
- [ ] Add database migration validation from an empty database and supported upgrade path.
- [ ] Add dependency, secret, container, and static security scanning.
- [ ] Keep CI deterministic and avoid relying on developer-local state.
- [ ] Do not manually trigger workflows unless explicitly authorized by the user.

### 10B. Runtime and infrastructure
- [ ] Separate local development, staging, and production configuration safely.
- [ ] Review Dockerfiles for non-root users, minimal images, pinned versions, health checks, and graceful shutdown.
- [ ] Harden MySQL, Redis, Kafka, gateway, and service network boundaries.
- [ ] Define production secrets management and rotation without committing secret values.
- [ ] Add resource limits, startup dependencies, readiness/liveness probes, and restart policies.
- [ ] Review TLS, secure headers, rate limiting, request size limits, and gateway routing.
- [ ] Document deployment, rollback, migration, and disaster-recovery procedures.

### 10C. Observability and operations
- [ ] Add structured logs with request, trace, correlation, order, and event identifiers where safe.
- [ ] Ensure sensitive values and personal data are redacted.
- [ ] Add distributed tracing across gateway and service boundaries.
- [ ] Expand Prometheus metrics and Grafana dashboards for latency, traffic, errors, saturation, queue/outbox lag, payment outcomes, and inventory failures.
- [ ] Configure actionable alerts and document ownership/severity/runbooks.
- [ ] Add outbox backlog, dead-letter, payment reconciliation, and failed-notification operational views.
- [ ] Add database backup schedule, restore drills, retention, and recovery-point/recovery-time objectives.
- [ ] Add capacity/load testing for critical paths and document results.
- [ ] Review dependency update and vulnerability response process.

### 10D. Repository quality and documentation
- [ ] Review tracked backup and diagnostic artifacts; determine whether each is needed before removing or relocating it.
- [ ] Improve `.gitignore` for generated files, local state, logs, backups, and build outputs.
- [ ] Do not inspect or commit diagnostic files that may contain secrets or personal data without explicit need and authorization.
- [ ] Update root README with architecture, prerequisites, local setup, service ports, migrations, test commands, and troubleshooting.
- [ ] Add architecture diagrams and API/event documentation where useful.
- [ ] Add operational runbooks for deployment, rollback, backup/restore, incident response, payment reconciliation, and dead-letter replay.
- [ ] Verify licensing, dependency notices, and release/versioning conventions.

### Exit criteria
- [ ] CI validates backend, frontend, migrations, contracts, and security checks.
- [ ] Production configuration and deployment process are documented and reproducible.
- [ ] Dashboards, alerts, structured logs, and tracing support incident diagnosis.
- [ ] Backup restoration and rollback procedures have been exercised and documented.
- [ ] Repository contains no accidental secrets, unnecessary local artifacts, or misleading setup instructions.

**Evidence / Notes:**
- GitHub Actions CI run [#1523](https://github.com/itspro666/ShopSphere/actions/runs/48236311286) completed successfully for commit `96876be3d3433fc71883158583001fa7ce83ec55`. The newer run [#48239409861](https://github.com/itspro666/ShopSphere/actions/runs/48239409861) also passed on `6351c04098662b0119d4c45edae4ca385a43d9a3`, including Maven verification (Docker-backed integration/security tests), frontend dependency installation/audit, lint, and production build. This is GitHub CI evidence only; it does not prove local Compose startup, applied migrations, live provider callbacks, production deployment, or backup/restore acceptance.
- Deployment configuration validation also has a successful automated run recorded for this branch; production environment and runtime acceptance remain separate gates. Phase 10 remains IN PROGRESS.

---

### Additional deployment, CORS, and logging review (2026-11-29)
- Gateway topology review: `docker-compose.yml` publishes the gateway and service ports on host loopback only. This reduces direct remote access through host-published ports, but Docker's default shared application network still permits container-to-container reachability; loopback publishing is not an internal service-isolation boundary. Production deployment must restrict service ingress to the gateway and explicitly segment service/database/broker networks before claiming gateway-only access.
- The gateway rate-limit zone keys on `$http_cf_connecting_ip`. This is trustworthy only when the gateway is reachable exclusively through the configured Cloudflare Tunnel/edge path that overwrites that header. The Compose loopback binding supports that intended topology, but a local/direct path can supply an arbitrary header. Keep the application interceptor on the socket peer address until an explicit trusted-proxy contract and ingress allowlist are deployed; do not enable framework-wide forwarded-header trust.
- The Nginx access log previously recorded raw `X-Forwarded-For`, `CF-Connecting-IP`, and `$request` (which includes query strings). Replaced this diagnostic format with status, method, and normalized path only, avoiding query-string and forwarded-header values in routine access logs. This is a source change; Nginx syntax/runtime validation has not been run.
- CORS review: the frontend Vite server proxies `/api` and `/media` to the local gateway, and the gateway routes the API under the same origin. The user-service OAuth2 flow uses a short-lived session for authorization state while the application security context remains JWT/stateless. No permissive wildcard CORS policy was found in the reviewed security configuration. Keep same-origin proxying as the default; if a separate production frontend origin is introduced, define exact allowed origins/methods/headers and credential behavior per service rather than enabling wildcard origins. Environment-specific deployment origins still need confirmation.
- Customer order ownership review: create/idempotency lookup is scoped by authenticated user ID; get/history queries are user-scoped; cancellation locks the order and filters by owner before mutation. This is source review only; runtime authorization tests remain pending.
- Payment event/outbox review: `OutboxRelay` locks pending rows with `FOR UPDATE SKIP LOCKED`, publishes using the aggregate key, and marks rows published in the same database transaction. This is an at-least-once handoff: a broker acknowledgement followed by a database commit failure can cause a republish. Consumer deduplication is therefore required.
- Hardened consumer deduplication: Order Service and Payment Service now claim an event ID with a MySQL `INSERT IGNORE` on the existing `processed_events` primary key at the start of the same transaction as the event's database effects. A duplicate claim returns zero and skips processing; a failed handler rolls back the claim with its business changes. This closes the prior check-then-save race for concurrent duplicate deliveries. Unit tests were added for both listeners' duplicate-skip behavior; they have not been run, and MySQL concurrency integration coverage remains pending.
- Payment initiation review found two additional safeguards were needed. Payment rows are now `saveAndFlush`ed before external provider order creation so the unique `order_id` constraint is checked before any provider side effect. Razorpay order creation now looks up the merchant receipt before creating, validates the recovered provider order's ID/receipt/amount/currency, and repeats the lookup after an ambiguous create failure so a redelivery can recover an order whose HTTP response was lost. This uses Razorpay's documented receipt filter and unique receipt field; confirm this behavior against the configured Razorpay test account during local integration verification.
- Historical residual-risk note superseded by the subsequent increments below: checkout provider I/O was moved to a dedicated PAYMENT_EVENTS consumer; order email now uses a durable notification outbox; and the shared Kafka outbox now has persisted retry/dead-letter handling. At-least-once duplicate-delivery windows remain documented, and runtime verification is pending.
- Gateway log-format mismatch correction: `gateway/nginx.conf` now points `access_log` to the defined `access_safe` format (status, method, normalized path only), commit `45ade90ce9fbe0d7ed54007fc9d8e43d21b4e3d2`. Nginx configuration validation was intentionally not run.
- Relevant implementation commits: `cf954e9` (atomic event claim repository), `a3c0b7e` (order consumer claim), `9a026e2` (payment consumer claim), `e64a13f` (Razorpay receipt recovery), `e7165ef` (flush unique payment row before provider call), and `c88fd8e`/`5f39509` (listener idempotency unit tests).
- Payment checkout initiation is now split into two durable stages. The ORDER_EVENTS consumer persists the payment row and a `PaymentCheckoutRequested` outbox command in its transaction. A dedicated PAYMENT_EVENTS consumer calls the payment provider without an open database transaction, then atomically claims the command event, locks the payment row, stores the provider order, and publishes `PaymentInitiated`. If the provider accepted a request but the response/local commit was lost, Razorpay's stable-receipt lookup recovers the same order on redelivery. Provider I/O is no longer performed inside the original PaymentRequested listener transaction.
- Order email delivery now uses a dedicated payment-database notification outbox (forward-only V6 migration). Order confirmation/cancellation events enqueue recipient, subject, and body in the same transaction as event deduplication. A scheduled dispatcher claims messages with `FOR UPDATE SKIP LOCKED`, commits a 10-minute lease, sends outside the transaction, and records SENT or retry state. Retries use capped exponential backoff (30 seconds up to 6 hours); after eight attempts the message becomes DEAD. The stored error is only an exception class name, not the exception message.
- Notification delivery is intentionally at-least-once: a process crash after the mail provider accepts a message but before SENT is committed can result in a duplicate after lease expiry. SMTP does not provide a universal idempotency key; this limitation is documented and must not be represented as exactly-once delivery. Added a default 30-day retention purge for SENT notification records (configurable retention days and cron); DEAD records are retained until explicit operator action.
- Added ADMIN-only notification dead-letter operations: GET `/api/admin/notifications/outbox/dead` exposes up to 100 metadata-only DEAD records (no recipient/subject/body), and POST `/api/admin/notifications/outbox/{id}/replay` explicitly requeues only DEAD records. Replay may duplicate a notification if the previous provider outcome was ambiguous; operators must investigate before replay. Authorization is enforced at controller and service layers.
- Implementation details and verification status are recorded in `PHASE1_IMPLEMENTATION_LOG_2026-11-29.md`. These source changes have not been tested or built.
- Added unit tests for notification retry/dead-letter state and successful terminal delivery. Tests have not been run. Scheduling is enabled in Payment Service for the dispatcher.
- Historical blocker superseded by the **Shared Kafka outbox retry and dead-letter increment** below: coordinated forward-only migrations were added for all four service databases, with persisted retry scheduling and dead-letter state. Source verification remains pending.
- Implementation commits for this increment include `f7cf7c2` (durable checkout/email routing), `61f9a8b` (checkout provider call outside DB transaction), `a90b0ff` (notification outbox V6), `5dc4515`/`f777e0e`/`2c1e1e3`/`218080a` (notification outbox entity/repository/service/dispatcher), `e5825f3` (transactional notification enqueue), `770fa05` (scheduled dispatch), and `3ec573d` (notification lifecycle tests).
- No tests, builds, Nginx checks, or GitHub Actions were run for this review. Phase 1 remains IN PROGRESS.

## 4. Cross-phase engineering standards

These apply to every phase:

### Security and privacy
- Authorization must be enforced in backend services, not only in the UI.
- Validate and normalize all untrusted input at service boundaries.
- Use least privilege for service identities and database access.
- Never log passwords, OTPs, JWTs, payment secrets, provider signatures, or full sensitive personal data.
- Do not inspect `.env` contents. Do not add secrets to code, tests, docs, fixtures, or commits.
- External AI integrations must receive only the minimum necessary data and must not be trusted to authorize actions.

### Data and event integrity
- Use Flyway migrations; never edit a migration already applied to a shared environment.
- Preserve historical order, payment, refund, inventory, and audit snapshots.
- Design consumers for at-least-once delivery: idempotency and deduplication are mandatory.
- Use explicit state machines and validate every state transition.
- Prefer transactional outbox/inbox patterns for cross-service consistency.
- Make money calculations decimal-safe; never use floating-point arithmetic for currency.

### API and frontend
- Keep API response/error conventions consistent.
- Add pagination for potentially unbounded lists.
- Enforce ownership checks for customer resources.
- Provide loading, empty, error, retry, and success states.
- Maintain responsive and accessible UI behavior.
- Avoid breaking API contracts without a documented migration plan.

### Quality and delivery
- Keep changes focused and reviewable.
- Add tests at the appropriate layer; do not rely only on mocks for critical payment/order/database behavior.
- Run only the checks that are authorized and feasible; report exact commands and results.
- Update README/API docs/this roadmap when behavior changes.
- Never state that a phase is complete while unchecked acceptance criteria remain.

---

## 5. Current execution pointer

**Next action:** Continue with the lowest incomplete Phase 1 security/payment acceptance item on `codex/sprint-verification`. Use source review and the repository's automatic CI evidence; do not manually dispatch workflows. Keep provider, migration, production, and other environment-dependent acceptance gates explicitly open until authorized evidence exists.

**Current phase:** Phase 1  
**Current phase status:** IN PROGRESS  
**Last completed phase:** None  
**Last implementation branch/PR:** `codex/sprint-verification` / Draft PR #4. Phase 1 includes session-version revocation, admin MFA controls, payment/refund reconciliation and compensation, durable outbox/retry handling, and authentication hardening. GitHub CI is green on the latest recorded commit; real-provider, migration, production, and runtime acceptance remain open.


- Notification outbox operations increment (2026-11-29): added ADMIN-only GET `/api/admin/notifications/outbox/dead` returning up to 100 DEAD message metadata records (ID, status, attempt count, creation time, safe error code; no recipient or message body), and POST `/api/admin/notifications/outbox/{id}/replay` to requeue a DEAD message only. The entity transition rejects replay for non-DEAD records; replay resets attempt count and schedules immediate dispatch. Added a configurable 30-day SENT-record retention purge (minimum one day; default daily at 03:30). DEAD records are intentionally retained. Changes have not been built or tested.
- Commits: `4fde039` (guarded dead-letter replay transition), `afe9f9b` (repository operations queries), `29379d5` (admin service), `092d26c` (admin controller), and `f047039` (SENT retention job).
- Historical planning note superseded by the **Shared Kafka outbox retry and dead-letter increment** immediately below. The active Flyway histories were subsequently mapped and coordinated forward-only migrations were added for Order, Product, User, and Payment databases.


### Shared Kafka outbox retry and dead-letter increment (2026-11-29)
- Mapped the active Flyway history for all four databases that create `outbox_events`: Order V1, Product V1, User V1, and Payment V1. Added coordinated forward-only migrations Order V5, Product V5, User V5, and Payment V7; no applied migration was edited.
- Added persisted `next_attempt_at`, two-minute claim leases, per-claim tokens, dead-letter timestamps, and safe error-class codes. Batch claims use `FOR UPDATE SKIP LOCKED` and are committed before Kafka I/O; broker sends no longer hold the database transaction open.
- Failed sends use persisted exponential retry (30 seconds doubling to a six-hour cap) and move to DEAD after eight failed attempts. Expired leases for exhausted attempts are also terminalized.
- Added ADMIN-only GET `/api/admin/outbox/dead` (up to 100 metadata-only records) and POST `/api/admin/outbox/{id}/replay` (only DEAD records; resets retry state). The endpoint is shared by services importing the common module; method-level authorization is enforced.
- Delivery remains at-least-once: broker acknowledgement followed by a failed local acknowledgement write can cause duplicate publication. Consumers must continue to use atomic idempotency claims.
- Source changes have not been built or tested. Keep Phase 1 IN PROGRESS until the user's local verification and remaining acceptance criteria are complete.


### Docker network segmentation increment (2026-11-29)
- Segmented Compose ingress into dedicated gateway-to-service networks. Gateway joins only the four service-ingress networks; each service joins its own ingress network and its own egress network.
- Added an internal backend-data network for MySQL, Redis, Kafka, and application infrastructure access. Added a dedicated internal Order-to-Product network for the existing synchronous catalogue/inventory call. Prometheus joins the backend-data and observability networks; Grafana joins only observability.
- Added `docs/operations/NETWORK_SECURITY.md` documenting the topology, local loopback-published development ports, production requirement to publish only approved gateway/tunnel ingress, and the Cloudflare trusted-header contract.
- The Cloudflare Tunnel is not provisioned by this Compose file. The CF-Connecting-IP rate-limit key is safe only when the deployed tunnel/edge overwrites the header and direct untrusted gateway ingress is blocked. Application-level abuse controls continue to use the socket peer and do not trust forwarded headers.
- Compose rendering, DNS/connectivity, service reachability, Nginx behavior, and production tunnel policy have not been verified. Treat this as source-level network segmentation, not proof of production isolation.

- Network topology refinement: removed redundant per-service egress networks. Each service's dedicated gateway-facing bridge also provides its outbound route, avoiding multiple competing default gateways; the gateway remains the only peer on each service-specific ingress network.
### JWT claim-contract hardening and ownership review (2026-11-29)
- Hardened the shared JWT issuer/verifier: token issuance now rejects blank identity/subject values and empty/invalid role lists; verification requires the signed token to contain a nonblank user ID and subject, a nonnegative numeric token-version claim, a boolean phone-verification claim, and a nonempty list of nonblank string roles.
- Redis token-version values are now explicitly rejected when malformed or negative instead of allowing an invalid stored value to be interpreted ambiguously. Redis access remains fail-closed for issuance, verification, and revocation.
- Added unit coverage for invalid issuance inputs and malformed Redis version state. Corrected the existing session-revocation test to stub the Redis increment result so it exercises the intended successful revocation path before checking that the old token is rejected.
- Source-level ownership review confirmed that customer order history and detail reads are scoped by authenticated user ID; cancellation locks the order and filters by owner before changing state. Payment verification and mock completion both load the payment by order ID and authenticated user ID. Admin payment reconciliation/refund operations have HTTP-layer admin-role checks and service-layer authorization checks.
- The review did not yet cover every route in every service. Continue the full endpoint inventory and authorization review before declaring the security pass complete.
- No tests, builds, Docker Compose validation, Nginx validation, or GitHub Actions were run. Phase 1 remains IN PROGRESS.


### Razorpay webhook deduplication race fix (2026-11-29)
- Replaced Payment Service's webhook `existsById` then `save` sequence with the shared atomic `INSERT IGNORE` event claim. The claim and payment/refund state changes share one transaction, preventing concurrent deliveries of the same provider event from both applying effects.
- Added a duplicate-delivery unit test asserting that a failed atomic claim skips payment lookup and mutation.
- This is source-level coverage only; tests and builds remain intentionally deferred to the user's Windows environment. MySQL concurrency integration verification is still required.
- Updated `PHASE1_IMPLEMENTATION_LOG_2026-11-29.md`; Phase 1 remains IN PROGRESS.


### Focused authorization and product-media source review (2026-11-29)
- Rechecked the current user, product, order, payment, cart, AI, and media controllers against service-layer ownership/role checks and service security configurations. Customer operations require authentication; intended public auth/OAuth, catalogue/media, health/docs, and Razorpay webhook routes remain public. Product/payment/outbox administration uses ADMIN enforcement at the applicable HTTP and/or method/service layers.
- Reviewed product image ingestion and storage controls: HTTPS/443, exact host allowlist, public-unicast DNS resolution at socket connection, bounded bytes/dimensions/pixels, content-type/format matching, JPEG decode/re-encode, UUID filenames, and validated root-confined reads/deletes.
- No obvious high-impact defect justified a rushed source change. This is source review only; negative authorization cases, OAuth callback behavior, trusted-proxy deployment, and image-fetch integration still require local verification.
- Razorpay checkout signature verification is local HMAC; provider payment retrieval is network I/O with a configured 10-second read timeout and currently holds the payment row lock. No rushed transaction rewrite was made; a safe split requires a locked finalization recheck.
- No tests, builds, migrations, Compose/Nginx checks, or manual workflows were run. Phase 1 remains IN PROGRESS.


### Product inventory event deduplication race fix (2026-11-29)
- Product Service now atomically claims incoming order-event IDs using the shared MySQL `INSERT IGNORE` repository operation before inventory effects, in the same transaction. This closes the prior check-then-save race where concurrent duplicate `OrderPlaced` deliveries could both pass the existence check.
- Added basic event ID and aggregate ID validation before claim. Handler failure rolls back the claim with reservation/stock changes; duplicate deliveries skip processing.
- Implementation commit: `cac2bb89446a2ea5bb31cce11cb2d9ab68b9be06`. Details are in `PHASE1_IMPLEMENTATION_LOG_2026-11-29.md`.
- No tests/builds or MySQL concurrency integration checks were run. Keep the relevant Phase 1 verification criteria unchecked and Phase 1 IN PROGRESS.


### Inventory regression coverage and payment lifecycle follow-up (2026-11-29)
- Added an unrun Product Service regression test proving a duplicate `OrderPlaced` event claim skips product/reservation reads, outbox effects, and cache invalidation. Test source: `product-service/src/test/java/com/shopsphere/product/service/InventoryEventListenerIdempotencyTest.java`.
- Follow-up source review confirmed the reservation expiry decision remains serialized by Order Service's order-row lock; Product Service only confirms/releases stock after the resulting order event. Refund provider calls are outside DB transactions; retry requires provider-confirmed FAILED and uncertain resume reuses the persisted idempotency key/receipt.
- Remaining known item: Razorpay payment verification still fetches provider payment details while holding the payment row lock. No rushed rewrite; a safe split needs snapshot validation, provider I/O outside the transaction, and locked finalization rechecks with concurrency tests.
- Test/build/provider integration verification remains pending. Phase 1 stays IN PROGRESS.


### Duplicate product-line inventory validation (2026-11-29)
- Fixed a source-level inventory correctness gap: duplicate product IDs within one order are now aggregated before stock validation and reservation, with checked integer addition and deterministic locking of each distinct product once.
- Empty/malformed item arrays, blank product IDs, and non-positive quantities now emit `InventoryRejected` rather than creating an empty reservation.
- Commit: `3c507f775bb49389b6a5f4e86c749348a7b9e6e8`. No tests/builds or runtime checks were run; Phase 1 remains IN PROGRESS.


### Razorpay verification transaction-boundary hardening (2026-11-29)
- Customer verification now performs provider network I/O outside a database transaction and payment row lock, then uses a short locked finalization transaction with owner, payment identity, provider order, amount, currency, and state rechecks.
- A concurrent webhook that already captured the same provider payment is handled idempotently; conflicting capture/state changes fail closed. Provider response null checks and exact minor-unit conversion were added.
- Commit: `56bc6566e19856a4289695b0b005fced9f9e7e65`. No tests/builds/provider integration checks were run; concurrency coverage and local verification remain required. Phase 1 remains IN PROGRESS.

- Updated the existing payment webhook test fixture for the new PaymentService transaction-manager dependency (commit `8c4b5bedd300aa3106b968e0d19c14cbe30821cc`). No test execution was performed.


### Payment/webhook and cancellation coordination review (2026-11-29)
- Source review traced order-row locking across payment success, customer cancellation, and reservation expiry. A late captured payment against a cancelled order emits a durable `RefundRequested` event; Payment Service persists a deterministic attempt key before provider I/O and treats repeated requests for an existing refund attempt as idempotent. If payment success wins the order lock before expiry, the order is confirmed and the expiry handler asks Product Service to finalize the reservation.
- Hardened Razorpay payment/refund response parsing against empty/non-object JSON bodies and incomplete payment fields. Service-level refund checks continue to validate payment identity, amount, currency, receipt, and attempt identity.
- Commit: `f081f9d89f28d37e6852995a5fbca3a0956cc994`. No tests/builds/provider integration checks were run. Cross-service concurrent event ordering remains an acceptance item; Phase 1 stays IN PROGRESS.


### OAuth provider email trust-boundary review (2026-11-29)
- Changed Facebook OAuth handling so a returned email field is no longer treated as an explicit verified-email assertion. Existing linked Facebook provider subjects continue to work; first-time Facebook identities fail closed until a dedicated verified-email/account-linking flow exists. Google OIDC continues to rely on the provider's explicit `email_verified` claim.
- This intentionally trades first-time Facebook sign-in availability for protection against unsafe account linking. Tests and real provider callback verification remain pending. Source commit: `b1d4badd25938518350d4c8b30128ee5d31aaa32`.


### WhatsApp customer-initiated phone verification (2026-11-29)
- Implemented a direct Meta Cloud API inbound-message verification path with a `wa.me` deep link; ShopSphere does not send a paid authentication template. Customers must tap Send in WhatsApp.
- Challenges are high-entropy, SHA-256 hashed, single-use, five-minute MySQL records consumed under row lock in the same transaction as phone verification. Redis enforces a per-account 60-second request cooldown.
- Meta webhook GET verification and raw-body `X-Hub-Signature-256` HMAC validation are implemented. The configured WhatsApp phone-number ID is checked, and the sender must match the exact E.164 number submitted by the authenticated user.
- Added User Service V6 unique nullable phone constraint and V7 challenge table, authenticated request/status endpoints, JWT refresh after successful verification, Account & Security UI integration, Docker/environment settings, Nginx routing, and `docs/operations/WHATSAPP_PHONE_VERIFICATION.md`.
- **Not yet operationally enabled:** Meta Business/WABA setup, callback registration, secrets, public HTTPS reachability, and duplicate phone-data review remain necessary. No migration, tests, build, Docker check, or provider callback was run. Keep Phase 1 IN PROGRESS.


### Payment and notification recovery documentation (2026-11-29)
- Added `docs/operations/PAYMENT_RECOVERY_RUNBOOK.md` covering ADMIN-only payment reconciliation, refund inspection/reconciliation, uncertain refund resume, provider-confirmed failed refund retry, notification dead-letter replay, Kafka outbox replay precautions, incident evidence, and production verification prerequisites.
- The runbook reflects current source-level endpoint contracts and explicitly warns that replay/retry may have duplicate-delivery implications. It does not authorize manual database edits or unsafe creation of replacement refund attempts.
- Documentation only. No tests, builds, migrations, provider calls, or runtime checks were run. Phase 1 remains IN PROGRESS.


### Admin MFA security implementation (2026-11-29) — source authored, verification pending
- Added the forward-only User Service V8 migration for encrypted TOTP credentials, pending enrollment secret, single-use recovery-code hashes, audit events, TOTP replay state, optimistic row version, and one-time legacy-session-revocation marker.
- Added RFC 6238 TOTP (30-second step, six digits, ±1 step, injectable UTC clock), AES-256-GCM encryption with fresh nonce and user/purpose AAD, Redis-backed five-minute single-use admin tickets, a five-attempt per-ticket limit plus ten failed codes per account per 15 minutes, BCrypt-hashed 128-bit recovery codes, and audit records.
- Extended the shared JWT principal/verifier/filter with an explicit `adminMfa` assertion. Legacy/missing-claim tokens and false-claim tokens have ADMIN removed from effective principal roles and are not granted `ROLE_ADMIN`.
- Password and OAuth administrator sign-in now issue only restricted enrollment/challenge tickets. Customer authentication remains on the existing token path. Initial admin enrollment revokes pre-MFA admin token versions once before ticket issuance.
- Added the frontend enrollment/challenge page and hooked both password and OAuth callback flows to it. The UI supports manual authenticator setup, TOTP/recovery challenges, an explicit recovery-code save acknowledgement before persisting the admin session, a post-recovery-use warning, and a protected Admin → MFA & Recovery page for one-time recovery-code regeneration. QR rendering remains a follow-up item.
- Added `ADMIN_MFA_ENCRYPTION_KEY` configuration plumbing and `docs/operations/ADMIN_MFA_ROLLOUT.md`. Production startup requires a valid Base64 32-byte key. No key value has been generated or committed.
- Source files changed include `common/.../JwtPrincipal.java`, `JwtTokenService.java`, `JwtAuthenticationFilter.java`; User Service V8, MFA domain/repository/service/controller classes, AuthService/AuthController/OAuth success/exchange/security config; and the frontend auth service/types/pages/router.
- **Not verified or activated:** V8 has not been applied; no tests/builds/runtime checks, provider callbacks, Docker checks, or manual workflow runs were performed. The common module must be rebuilt/redeployed to every service together. Cross-service auth, password/OAuth, enrollment, TOTP replay, recovery-code, ticket-expiry/concurrency, outage, and customer-regression checks remain pending.
- Authenticator replacement, operator-assisted dual-control recovery, QR rendering, and versioned encryption-key rotation support remain follow-up work. Do not rotate the configured key until versioned rotation support exists.
- Phase 1 remains IN PROGRESS and PR #2 remains draft. See `docs/security/ADMIN_MFA_DESIGN.md` and `docs/operations/ADMIN_MFA_ROLLOUT.md`.


### Kafka consumer aggregate and envelope validation follow-up (2026-11-29)
- Order Service no longer commits a processed-event claim when the referenced order aggregate is missing. The handler throws so the claim rolls back with the transaction and the configured Kafka retry/dead-letter path can preserve the event for investigation.
- Order Service and Payment Service now validate event ID, aggregate ID, event type, and object payload before claiming the event.
- Source-only changes; Kafka retry/DLT behavior, transaction rollback, and event ordering have not been verified. Keep Phase 1 IN PROGRESS.

### Inventory reservation finalization consistency (2026-11-29)
- Product Service now rejects OrderConfirmed events when the reservation is missing or already released, instead of silently committing the processed-event claim. A missing reservation remains an allowed no-op for OrderCancelled because an InventoryRejected order has no reservation to release.
- Terminal reservation-state contradictions fail visibly for operator investigation. Regression-test source was added but not executed. Kafka/DLT and database rollback behavior remain unverified; Phase 1 remains IN PROGRESS.

### Shared outbox per-aggregate ordering follow-up (2026-11-29)
- Outbox relay eligibility now prevents a later unpublished event from being claimed while an earlier event for the same topic and aggregate key remains unpublished. This closes a multi-instance SKIP LOCKED ordering gap; dead-lettered predecessors block later aggregate events until operator resolution/replay.
- The relay remains at-least-once. SQL execution, multi-instance concurrency, and dead-letter replay ordering are unverified and remain local acceptance checks. Phase 1 remains IN PROGRESS.

### Payment checkout event identity validation (2026-11-29)
- Payment Service's dedicated checkout consumer now rejects malformed object payloads and aggregate/payload order-ID mismatches before any payment lookup or provider request.
- Regression-test source covers both rejection cases; it has not been executed. Provider calls remain outside DB transactions. Receipt-based recovery and overlapping duplicate-delivery behavior still require provider integration/concurrency verification.
- No tests, builds, provider calls, database checks, or workflows were run. Phase 1 remains IN PROGRESS.

### Payment provider fail-closed startup policy (2026-11-29)
- Payment Service no longer silently defaults to the mock provider. `PAYMENT_PROVIDER` and `APP_ENV` are required; mock mode is available only when explicitly selected in the development environment, and mock completion must also be explicitly enabled.
- Payment Service's database password no longer falls back to a committed development value. Compose passes APP_ENV to the service.
- Added a source-level regression case for rejecting production mock mode; no tests were executed. Deployment configuration and startup behavior remain to be verified locally. Phase 1 remains IN PROGRESS.


### OAuth linked-identity account binding (2026-11-29)
- The OAuth success callback now resolves the ShopSphere account using the already-linked provider+subject identity, not the provider's mutable email attribute. An identity without an established link fails closed; the returned local account must be enabled and locally email-verified.
- Added regression-test source for a provider email change on an existing linked identity. Not executed.
- No tests, builds, OAuth provider calls, migrations, or workflows were run. Google OIDC and Facebook callback behavior remain local verification gates. Phase 1 remains IN PROGRESS.


### Checkout idempotency replay consistency (2026-11-29)
- When a checkout retry arrives after the original cart has been cleared, the existing order is now replayed only if payment method, delivery selection, and supplied address fields match the persisted order snapshot. Changed options return the established idempotency conflict response.
- Regression-test source added for matching and mismatching replay options; not executed. No tests, builds, database checks, or workflows were run. Phase 1 remains IN PROGRESS.


### Payment order-event aggregate binding (2026-11-29)
- Payment Service now rejects PaymentRequested, RefundRequested, OrderConfirmed, and OrderCancelled events unless payload `orderId` exactly matches the event aggregate ID, before claiming the event. Refund and notification routing uses the validated aggregate ID.
- Added regression-test source for mismatched and valid refund routing; not executed. No tests, builds, provider calls, database checks, or workflows were run. Phase 1 remains IN PROGRESS.


### Payment notification recipient validation (2026-11-29)
- Payment Service now rejects OrderConfirmed/OrderCancelled events with missing or oversized customer email before claiming them; it no longer silently drops notification work. Added regression-test source; not executed. Phase 1 remains IN PROGRESS.


### Order saga incoming-event validation (2026-11-29)
- Order Service validates supported inventory/payment event payload `orderId` against the envelope aggregate before processed-event claim. PaymentInitiated checkout references and amount/currency are validated; PaymentSucceeded requires a payment ID. Regression-test source added but not executed. Phase 1 remains IN PROGRESS.


### Payment checkout-to-order amount binding (2026-11-29)
- PaymentInitiated must now match the persisted order's total amount, currency, and RAZORPAY method before the order advances to AWAITING_PAYMENT. Added regression-test source; not executed. Phase 1 remains IN PROGRESS.


### Order payment-method transition enforcement (2026-11-29)
- PaymentAuthorized is now accepted only for COD orders; PaymentInitiated, PaymentSucceeded, and PaymentFailed only for Razorpay orders. Added regression-test source for cross-method event rejection; not executed. Phase 1 remains IN PROGRESS.


### Inventory event aggregate binding (2026-11-29)
- Product Service now requires payload `orderId` to exactly match envelope `aggregateId` for OrderPlaced, OrderConfirmed, and OrderCancelled before claiming or processing the event. Regression-test source added; not executed. Phase 1 remains IN PROGRESS.


### Payment checkout null-envelope handling (2026-11-29)
- Payment checkout listener now explicitly rejects JSON `null` event envelopes before dispatch; regression-test source added and not executed. Phase 1 remains IN PROGRESS.


### Reservation-expiry duplicate confirmation prevention (2026-11-30)
- Order Service no longer republishes `OrderConfirmed` when handling a reservation-expiry event for an order that is already confirmed. The original payment-success transaction already emitted the canonical confirmation event; a second event could duplicate downstream notification/confirmation side effects.
- Added source regression coverage for the confirmed-order expiry path. Test source has not been executed.
- No tests, builds, migrations, provider calls, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


### Per-order payment checkout coordination (2026-11-30)
- Added a short-lived Redis lease keyed by order ID around the out-of-transaction provider checkout call. The current implementation uses a 60-second TTL; competing duplicate deliveries fail immediately without claiming the event or calling the provider, allowing Kafka redelivery/error-handler backoff. Lease release uses token-checked atomic compare-and-delete, and the lease expires automatically after 60 seconds if a worker crashes. This source behavior supersedes earlier notes describing wait/poll behavior or a 30-second TTL.
- Added regression-test source for the competing-delivery path; not executed. Redis/Kafka multi-instance behavior and Razorpay receipt recovery remain integration verification gates. Phase 1 remains IN PROGRESS.

- Login timing hardening: `AuthService` now performs a BCrypt verification against a process-local random dummy hash when the submitted email does not resolve to an account. Unknown and known account paths therefore both perform password-hash verification before returning the same generic credential error. Added regression-test source asserting the dummy verification is performed; tests have not been run. The existing registration privacy test was updated for the dummy hash initialization. This reduces the straightforward unknown-email timing signal; it is not a guarantee of perfectly constant response time. No database migration or secret/configuration change is required.

- API gateway integration review found that payment-service administrative controllers use the `/api/admin/**` namespace, while the gateway only routed `/api/payments/**` and webhook paths. These authenticated refund, payment-reconciliation, and notification-outbox operations therefore fell through to the gateway's default 404. Added an explicit `/api/admin/**` proxy route to Payment Service. Backend ADMIN authorization remains enforced by Payment Service; this route does not make the endpoints public. Gateway configuration has not been rendered or runtime-verified. No database migration or API contract change.

### JWT session-version durability hardening (2026-12-01)
- Review of the Redis-backed token-version revocation path identified a durability risk: Redis AOF defaults to `appendfsync everysec`, which can lose a recently acknowledged revocation increment after an abrupt host failure. Since password reset/change commits only after the Redis increment succeeds, the active Compose Redis profile now uses `appendfsync always` so the revocation write is synchronously flushed before acknowledgement.
- Explicitly set `maxmemory-policy noeviction` so security/session-version keys are not evicted under memory pressure. AOF persistence and the existing persistent `redis_data` volume remain enabled.
- Added `docs/security/SESSION_LIFECYCLE.md` documenting access-token claims, the per-user version key, fail-closed behavior, lack of refresh tokens, Redis durability/restore requirements, acceptance checks, and an interview explanation. Linked it from the network security guide, root README, and interview guide.
- Production caveat: synchronous fsync adds write latency; production Redis must provide equivalent durable acknowledged writes and non-eviction. If Redis state is lost or restored stale, rotate the shared JWT signing key across every validating service before accepting traffic again.
- No application API or database migration change. Compose validation, Redis restart/persistence checks, Redis outage tests, cross-service revocation checks, builds, tests, and GitHub Actions were not run. Phase 1 remains IN PROGRESS; session-revocation acceptance criteria remain unchecked.

### Cross-service JWT revocation filter coverage (2026-12-09)
- Expanded the Redis Testcontainers integration coverage to use independent Redis clients representing the Product, Order, and Payment service instances, sharing the same token-version store.
- Added an authentication-filter regression test that accepts the issued token before revocation, expects HTTP 401 from every service filter after the shared version increment, and accepts a newly issued token afterward.
- This is automated test source only. It has not been executed in this work session; Docker/Testcontainers availability and the existing CI result must not be represented as a local test run. Redis restart/persistence and password-change transaction acceptance remain outstanding. Phase 1 remains IN PROGRESS.

### Administrator TOTP replay-guard regression coverage (2026-12-09)
- Added focused tests for the Redis atomic replay claim, exact three-minute claim TTL, duplicate-step rejection, null/unconfirmed claim rejection, and Redis-unavailable fail-closed behavior.
- Test source has not been executed in this work session. CI is the next verification gate; Redis durability/restart and end-to-end MFA transaction acceptance remain pending. Phase 1 remains IN PROGRESS.

### Security regression CI evidence (2026-12-09)
- GitHub Actions on commit `cf7cfb22d79d089c3c4fb6a8889c73f984fb8acc` completed successfully for both push and pull-request events. Maven verification ran with Docker available: `JwtTokenServiceRedisIntegrationTest` 2/2 passed; `AdminMfaReplayGuardTest` 4/4 passed; `AuthServicePasswordRevocationTest` 4/4 passed. The Product, Order, Payment, and User Maven modules completed with zero test failures.
- The Compose/Nginx and least-privilege workflow validation also passed. These results establish CI execution of the added cross-service filter/revocation and MFA replay-guard tests, not a full live multi-service deployment test or Redis restart/restore acceptance.
- Aligned the Redis Testcontainers command with the Compose security policy by explicitly enabling `noeviction` alongside AOF and `appendfsync always`. Phase 1 remains IN PROGRESS pending restart/restore, Redis-outage transaction, and full environment acceptance.

### Payment and event recovery behavior review (2026-12-09)
- Reviewed the shared Kafka outbox relay, aggregate-ordering query, claim leases, retry/dead-letter transitions, ADMIN replay controls, payment refund execution/reconciliation state machine, and notification outbox dispatcher/retention.
- Confirmed delivery is at-least-once: a provider/Kafka acceptance followed by a crash before the local SENT/published marker can produce a duplicate. The runbook now records this explicitly, plus the 10-minute notification SENDING lease, retry/backoff limits, 30-day default SENT retention, five-event Kafka batches, 120-second Kafka claim lease, and same-aggregate head-of-line blocking when an earlier event is dead-lettered.
- Added notification dead-letter replay state-transition tests. Source changes are pending CI; provider-side duplicate behavior, broker failure/recovery, and production operations remain unverified. Phase 1 remains IN PROGRESS.

### Notification outbox claim fencing (2026-12-09)
- Added a persisted per-attempt claim token and fenced SENT/RETRY/DEAD transitions against the currently stored token. A worker whose 10-minute lease expired cannot finalize or fail a row after another dispatcher has reclaimed it.
- Added unit tests for stale completion and stale failure attempts. A new Flyway migration adds the nullable token column; existing SENDING rows remain reclaimable because their next-attempt lease remains authoritative.
- This prevents stale database finalization but does not provide exactly-once email delivery. Provider-side duplicate behavior remains an operational limitation.

### Notification claim-fencing integration coverage (2026-12-09)
- Extended the MySQL Testcontainers concurrency suite to persist a notification claim, expire its lease, reclaim it with a second token, and prove that the first worker cannot mark the newer attempt SENT. The current token can finalize successfully and is cleared after completion.
- This is a database-backed test of token persistence and stale-worker fencing, beyond the domain unit tests. It remains subject to the current branch CI result; it does not simulate SMTP provider delivery or prove exactly-once email behavior.

### Razorpay signed-body replay protection (2026-12-16)
- Read-only review of the merged payment webhook implementation found that it deduplicated only the `x-razorpay-event-id` header. Razorpay's event-ID header is separate from the raw-body HMAC, so the same authentic signed body could be replayed with a changed event-ID header and reach the business handler again.
- Added a second transactional claim derived from SHA-256 of the exact raw request body, in addition to the existing provider event-ID claim. The provider event-ID claim is checked first, followed by the body fingerprint claim; both use the existing 36-character processed-event key schema and share the webhook transaction with payment/refund effects.
- Added regression tests for identical signed bodies with changed event IDs and reused event IDs with changed bodies. These tests are source additions only; they have not been executed in this work session. No migrations, `.env` changes, AI-service edits, local worktree changes, or manual Actions dispatches were made.
- Branch: `security/razorpay-webhook-body-replay-guard`. Automatic PR checks, if triggered by opening the PR, are not manually dispatched.

# Phase 1 Implementation Log — 2026-11-29

This file supplements `IMPLEMENTATION_ROADMAP.md`. Phase 1 remains **IN PROGRESS**. It does not override the canonical roadmap or its exit criteria.

## Notification outbox operational controls

Implemented on `feature/phase-1-security-payment-reliability`:

- Added an ADMIN-only endpoint `GET /api/admin/notifications/outbox/dead` that returns up to 100 dead-letter metadata records. It deliberately excludes recipient addresses, subjects, and message bodies.
- Added an ADMIN-only endpoint `POST /api/admin/notifications/outbox/{id}/replay`. Replay is explicit, accepts only DEAD messages, resets the attempt counter, clears the safe error code, and schedules immediate retry. This can duplicate a message if the original provider outcome was ambiguous; operators must investigate before replay.
- Added configurable retention for SENT notification records. Default is 30 days, configurable with `app.notifications.outbox-retention-days`; daily purge time defaults to 03:30 and can be configured with `app.notifications.outbox-retention-cron`. DEAD records are not automatically purged.
- Admin endpoints are protected both at controller and service layers with ADMIN role checks.

Files:
- `payment-service/src/main/java/com/shopsphere/payment/domain/NotificationOutboxMessage.java`
- `payment-service/src/main/java/com/shopsphere/payment/repo/NotificationOutboxRepository.java`
- `payment-service/src/main/java/com/shopsphere/payment/service/NotificationOutboxAdminService.java`
- `payment-service/src/main/java/com/shopsphere/payment/api/AdminNotificationOutboxController.java`
- `payment-service/src/main/java/com/shopsphere/payment/service/NotificationOutboxRetention.java`

## Shared generic Kafka outbox retry/dead-letter — implemented, verification pending

- Mapped the active Flyway history for all four databases that create `outbox_events`: Order V1, Product V1, User V1, and Payment V1.
- Added coordinated forward-only migrations: Order V5, Product V5, User V5, and Payment V7. No applied migration was edited.
- Added persisted retry scheduling, two-minute claim leases, claim tokens, dead-letter timestamps, and safe error-class codes.
- Batch claims use `FOR UPDATE SKIP LOCKED` and commit before Kafka I/O. Failed sends use capped exponential retry (30 seconds doubling to six hours) and become DEAD after eight failed attempts.
- Added ADMIN-only dead-letter listing and explicit replay endpoints. Replay accepts DEAD records only and resets retry state.
- Delivery remains at-least-once; a broker acknowledgement followed by a failed local acknowledgement write can cause duplicate publication. Consumers must remain idempotent.
- Source changes have not been built or tested.

## Verification

- No unit/integration tests, builds, migrations, or runtime checks were run.
- No GitHub Actions workflow was manually triggered or rerun.
- The new code remains unverified and must be checked locally on the user's Windows machine.
- Phase 1 remains **IN PROGRESS**.


## Payment webhook idempotency hardening

- Source review found a check-then-save race in Razorpay webhook deduplication: concurrent deliveries could both pass `existsById` before either transaction saved the event ID.
- Replaced the non-atomic check/save with the existing MySQL `INSERT IGNORE` event-claim repository method. The claim is performed in the same transaction as payment/refund state changes; duplicate claims return zero and skip processing, while handler failures roll back the claim with the transaction.
- Updated refund-webhook tests to stub and assert the atomic claim path, including a duplicate-delivery case that must skip payment lookup and state mutation.
- This is a source-level correction only. Tests/builds were not run; MySQL concurrent-delivery integration verification remains pending.

## Authorization review follow-up

- Reviewed the order, cart, payment, product, and user API controllers alongside their service-layer identity and role checks.
- Confirmed cart operations derive the Redis key from the authenticated principal; order reads, history, cancellation, and idempotency lookups are scoped to the authenticated user; payment verification and mock completion derive the user from the authenticated principal; payment and notification-outbox administration methods enforce `ROLE_ADMIN` at the service layer.
- Closed one defense-in-depth gap in the legacy product-create path: `CatalogService.create` now independently requires `ROLE_ADMIN`, in addition to the controller-level restriction. Product admin catalog operations already had service-level role checks.
- Source review only. Tests/builds and runtime verification remain intentionally deferred until the implementation pass is complete.


## Final focused source review — endpoint authorization and product media

- Rechecked the current user, product, order, payment, cart, AI, and media controllers against their service-layer ownership/role checks and the four service security configurations.
- Public routes are limited to the intended auth/OAuth entry points, catalogue browsing/media, health/docs, and the Razorpay webhook. Customer cart/order/payment/profile operations require authentication. Product and payment administration is guarded by ADMIN matchers and/or method-level checks; the common outbox admin endpoints use method security in the services that import them.
- Confirmed that the legacy product-create endpoint has both controller- and service-level ADMIN checks. Product catalogue GET rules do not bypass the admin methods' method-level authorization.
- Reviewed product image ingestion/storage: remote image fetches require HTTPS on port 443, exact host allowlisting, public unicast DNS resolution at connection time, bounded response bytes, bounded dimensions/pixels, content-type/format agreement, and decode/re-encode to metadata-free JPEG. Stored filenames are generated UUIDs; reads and deletes validate the filename before resolving under the media root.
- No clear high-impact defect was found in these reviewed paths that justified a rushed code change. The review is source-level, not runtime proof. OAuth callback behavior, trusted-proxy deployment, all role/ownership negative cases, and image-fetch integration behavior still need local verification.
- Payment verification's Razorpay signature check is local HMAC; the provider payment fetch is network I/O with a configured 10-second read timeout. It currently holds a payment row lock during that fetch. Moving it outside the transaction would require a carefully rechecked finalization state transition; no rushed transaction-boundary rewrite was made.
- No tests, builds, migrations, Compose/Nginx checks, or manual GitHub Actions were run. Phase 1 remains IN PROGRESS.


## Inventory event deduplication race fix

- Source review found Product Service's order-event consumer used a non-atomic `existsById` check followed by `save`. Concurrent delivery of the same `OrderPlaced` event could allow both transactions to proceed into inventory reservation logic.
- Replaced the check-then-save flow with the shared MySQL `INSERT IGNORE` atomic event claim, performed before business effects in the same transaction. Duplicate deliveries now return without applying inventory changes; a failed handler rolls back the claim with its inventory updates.
- Added validation for missing/blank/oversized event IDs and missing aggregate IDs before claiming.
- Source change committed as `cac2bb89446a2ea5bb31cce11cb2d9ab68b9be06`.
- No tests, builds, migrations, Compose checks, or runtime verification were run. MySQL concurrent-delivery integration coverage remains pending; Phase 1 remains IN PROGRESS.


## Inventory duplicate-delivery regression coverage

- Added `InventoryEventListenerIdempotencyTest` to assert that a duplicate `OrderPlaced` event whose atomic claim returns zero performs no product lookup, reservation lookup, outbox publication, or cache invalidation.
- Test source committed as `db5540998fb43edea512a6042cf26135dd47f0ee`. It has **not** been run.
- Follow-up source review of inventory expiry/payment races found the intended coordination remains in place: Product Service marks reservations `EXPIRY_PENDING` and asks Order Service to decide; Order Service serializes payment success versus expiry under the order row lock; Product Service only confirms/releases a reservation after the corresponding order event.
- Refund retry/resume source review confirmed provider calls occur outside the payment DB transaction and are guarded by persisted attempt keys/receipts; explicit retry requires provider-confirmed FAILED, while uncertain resume reuses the existing key. This is source review only; no provider integration or concurrency tests were run.
- The known Razorpay `PaymentService.verify` provider fetch still occurs while holding the payment row lock. It remains a focused optimization/reliability item, but no transaction rewrite was made without adding a dedicated snapshot/finalization boundary and race coverage.


## Inventory quantity aggregation hardening (2026-11-29)
- Follow-up review found that duplicate product IDs in a single `OrderPlaced` payload were validated independently against the same initial stock. The consumer could therefore approve each line even when their combined quantity exceeded available inventory, then fail during the later stock deductions.
- Product Service now validates a non-empty array of inventory lines, rejects blank product IDs and non-positive quantities, aggregates quantities by product ID with overflow protection, and locks/checks each distinct product once in deterministic product-ID order. The aggregate quantity is the amount reserved and recorded in the reservation.
- Invalid or empty item collections produce an `InventoryRejected` event instead of creating an empty reservation.
- Source-only commit: `3c507f775bb49389b6a5f4e86c749348a7b9e6e8`.
- No tests, builds, migrations, Docker checks, or runtime verification were run. Phase 1 remains IN PROGRESS.


## Razorpay verification transaction-boundary hardening (2026-11-29)
- Moved the customer payment-verification provider lookup out of the database transaction and pessimistic payment-row lock. The flow now reads an owner-scoped snapshot, validates the checkout signature, fetches the provider payment, then opens a short new transaction to lock and revalidate the same payment row before applying CAPTURED and writing the PaymentSucceeded outbox event.
- Finalization rechecks payment identity, provider order, amount, currency, ownership, and state. If a concurrent webhook already captured the same provider payment, verification returns the idempotent success response; a different captured payment or changed state is rejected for reconciliation.
- Provider responses are null-checked and amount conversion now requires exact minor-unit precision.
- Source-only commit: `56bc6566e19856a4289695b0b005fced9f9e7e65`.
- No tests, builds, migrations, provider calls, or runtime checks were run. Add focused concurrent verify/webhook coverage and verify on the user's Windows environment before accepting the change. Phase 1 remains IN PROGRESS.

- Updated the existing PaymentService webhook test fixture for the new transaction-manager constructor dependency (`8c4b5bedd300aa3106b968e0d19c14cbe30821cc`). The test was not run.


## Razorpay provider response validation follow-up (2026-11-29)
- Follow-up review of payment/webhook and order-cancellation coordination confirmed that order-row locking serializes payment success against reservation expiry/cancellation. If expiry/cancellation wins, a later captured payment emits a durable refund request; the payment-side handler persists a stable refund attempt key before provider I/O and repeated requests do not create a new attempt. If payment success wins, the order is confirmed and the expiry event requests reservation finalization. This is source review only; cross-service concurrency integration verification remains pending.
- Hardened Razorpay provider response parsing: payment lookup now explicitly rejects an empty/non-object body and incomplete payment identity/order/status/amount/currency fields. Refund create and refund lookup reject empty/non-object bodies instead of dereferencing null JSON nodes; incomplete refund fields are returned as invalid provider data for the service's existing strict identity/amount/currency/receipt validation to reject.
- Source-only commit: `f081f9d89f28d37e6852995a5fbca3a0956cc994`.
- No tests, builds, provider calls, migrations, Docker checks, or runtime verification were run. Phase 1 remains IN PROGRESS.


## OAuth email-verification trust-boundary hardening (2026-11-29)
- Authentication review found that the Facebook OAuth adapter treated the presence of a Meta Graph API `email` field as proof that the email address was verified. The field's presence is not an explicit email-verification assertion and must not be used to auto-link a new provider identity to an existing ShopSphere account.
- Facebook provider subjects that were already linked continue to authenticate. New Facebook identities are now rejected until a separate verified-email/account-linking flow is implemented. Google OIDC continues to use its explicit `email_verified` claim.
- This is a deliberate fail-closed behavior and temporarily limits first-time Facebook sign-in; it avoids account linking based only on an unverified email string.
- Source-only commit: `b1d4badd25938518350d4c8b30128ee5d31aaa32`. No tests/builds or OAuth provider integration checks were run. Phase 1 remains IN PROGRESS.


## OAuth success-handler identity normalization (2026-11-29)
- Tightened the OAuth success handler to accept only a non-blank String email claim; it no longer stringifies arbitrary attribute objects before account lookup.
- Email lookup now uses `Locale.ROOT` for deterministic case normalization regardless of the host machine's default locale.
- This is defense-in-depth around the provider adapter's normalized identity contract; it does not change the explicit Facebook first-time sign-in restriction described above.
- Source-only commit: `717dd06170ed9fe6a3f7fe09d8f1e4f3029d222d`. No tests, builds, OAuth provider calls, or callback verification were run.


## WhatsApp customer-initiated phone verification (2026-11-29)

- Added direct Meta WhatsApp Cloud API inbound-message verification. ShopSphere does not send an authentication template or outbound OTP: the authenticated customer requests a short-lived challenge, opens a pre-filled `wa.me` chat, and taps Send.
- The User Service stores only a SHA-256 hash of the high-entropy challenge in MySQL, expires it after five minutes, and atomically consumes it under a row lock in the same database transaction that marks the matching phone verified. A Redis per-account cooldown limits new challenges to one per 60 seconds.
- The webhook supports Meta's GET subscription handshake and validates POST `X-Hub-Signature-256` against the raw request body using the configured Meta App Secret. It also checks the configured WhatsApp phone-number ID before processing messages.
- The sender must match the exact E.164 phone stored on the authenticated ShopSphere account. A single-use challenge must match the expected `VERIFY <challenge>` message. Wrong senders cannot consume a challenge.
- Added a unique nullable phone constraint and a forward-only challenge-table migration (User Service V6 and V7). Existing duplicate non-null phone values must be reconciled before applying V6; no migration was executed.
- Added authenticated request/status APIs, refreshed JWT issuance after successful verification, and connected the Account & Security UI with automatic status polling. Existing SMS OTP remains available as a fallback.
- Added environment placeholders, Docker Compose propagation, gateway routing to User Service, and Meta setup documentation in `docs/operations/WHATSAPP_PHONE_VERIFICATION.md`.
- No Meta credentials, business phone, webhook registration, tests, builds, migrations, Docker checks, or provider callbacks were configured or executed. The feature remains source-implemented but unverified until Meta setup and local verification are completed.


## Payment and notification recovery runbook (2026-11-29)
- Added `docs/operations/PAYMENT_RECOVERY_RUNBOOK.md` based on a source review of the payment controller, payment/refund reconciliation services, refund execution coordinator, and notification dead-letter service.
- Documented the exact ADMIN operational endpoints and safe decision boundaries: reconcile only provider-matching captured payments; reconcile refunds by provider identity/amount/currency/receipt; resume uncertain attempts with the persisted key; retry only after provider-confirmed terminal failure; and treat notification/Kafka replay as potentially duplicate delivery.
- Added an incident checklist and clear unverified/deployment prerequisites. No source behavior or API contract was changed by this documentation increment.
- No tests, builds, migrations, provider calls, Docker checks, or runtime verification were run. Phase 1 remains IN PROGRESS.


## Admin MFA security design (2026-11-29)
- Reviewed the current User Service login and OAuth success/exchange paths, shared JWT issuance/verification/filter, and the existing ADMIN role enforcement model.
- Added `docs/security/ADMIN_MFA_DESIGN.md` as the security contract before implementation. It requires that ADMIN authority is granted centrally only after TOTP/recovery completion, including for Google/Facebook OAuth identities; un-enrolled admins receive restricted enrollment access only.
- The design specifies RFC 6238 TOTP with replay prevention, AES-256-GCM encryption under a dedicated secret-manager key, hashed single-use recovery codes, short-lived single-use challenge tickets, attempt throttling, audit events, and a controlled recovery process.
- No source code or database migration was changed in this increment. Admin MFA is not active or implemented. Customer login remains unchanged. No tests/builds/migrations were run.


## Administrator MFA source implementation (2026-11-29)

Authored the first end-to-end MFA source path for ADMIN identities:

- User Service V8 adds encrypted-credential state, pending enrollment, accepted TOTP step, legacy-session-revocation state, recovery-code hashes, and MFA audit storage. Migration V8 has not been applied.
- Added AES-256-GCM secret protection with dedicated `ADMIN_MFA_ENCRYPTION_KEY`, Base64 32-byte key validation, fresh 12-byte nonce, and user/purpose AAD. Production User Service startup fails closed for a missing or malformed key. MFA setup/challenge/completion/recovery responses and password/OAuth login results are explicitly no-store.
- Added RFC 6238 TOTP (HMAC-SHA1, 30 seconds, six digits, ±1 window, injectable UTC clock), persisted time-step replay prevention, five-minute one-time Redis tickets, five attempts per ticket plus ten failed codes per account in 15 minutes using atomic Redis increment/TTL scripts, and one-time BCrypt-hashed recovery codes.
- Password and OAuth admin logins now return restricted enrollment/challenge tickets rather than administrator access tokens. The common JWT verifier/filter and `JwtPrincipal` constructor remove effective ADMIN privileges without an explicit `adminMfa=true` assertion; legacy tokens without the claim no longer authorize admin APIs.
- First enrollment invalidates existing administrator token versions once, before issuing the enrollment ticket. Customer login continues to issue its existing customer access token.
- Added frontend handling for password and OAuth challenge outcomes, manual authenticator setup, TOTP/recovery challenge, a recovery-code save acknowledgement before saving the final admin session, a warning after recovery-code sign-in, and protected Admin → MFA & Recovery recovery-code regeneration UI.
- Added `docs/operations/ADMIN_MFA_ROLLOUT.md` with key setup, migration, cross-service rollout, and later acceptance sequence.

Source only. No tests, builds, migrations, Docker checks, provider calls, or runtime verification were performed. The new MFA path is not yet operationally activated. Remaining UI items include QR rendering only; the remaining backend lifecycle gaps include authenticator replacement, operator-assisted dual-control recovery, and versioned encryption-key rotation support. Authenticator replacement, dual-control operator recovery, and versioned key rotation support remain open. The source still needs local compile/review, automated security/concurrency coverage, V8 migration review/application, and coordinated rollout to every service using the shared JWT module. Phase 1 remains IN PROGRESS.

## WhatsApp challenge response cache protection follow-up (2026-11-29)
- Source review found that the authenticated WhatsApp request endpoint returned a short-lived `wa.me` URL containing the raw verification challenge without an explicit cache policy.
- Updated the endpoint to return `Cache-Control: no-store`, matching the existing no-store policy on WhatsApp status/JWT refresh and other authentication/MFA responses. Updated the WhatsApp operations guide to document the policy.
- Source-only commits: `6ac12516055e6d1478e5ae6670e3abdab947fda6` (controller) and `49dafab37b81199a90064d99b8083d17d8902c81` (operations guide). No tests, builds, migrations, provider callbacks, or runtime checks were run.

## Administrator MFA ticket concurrency hardening (2026-11-29)
- Source review identified a stale-read race: two concurrent requests could both read a valid Redis MFA ticket before one waited on the account's pessimistic row lock. Although credential/recovery state was also locked, the second request needed an authoritative ticket check after serialization.
- Updated ticket validation to acquire the account row lock and then re-read the ticket from Redis, requiring the exact original ticket payload to remain present before continuing. A request that waited behind a successful MFA operation now observes the consumed ticket and fails closed.
- This uses the existing per-account database lock and does not introduce a separate distributed lock or lease lifecycle.
- Source-only commit: `32dd61de65769d6d5e861ce161b8f5aa5e023a29`. No tests, builds, migrations, Redis checks, or runtime concurrency checks were run. Phase 1 remains IN PROGRESS.

## Administrator MFA enrollment cooldown consistency (2026-11-29)
- Follow-up review found that an enrollment ticket issued before an account-level failed-code cooldown could still retrieve the pending authenticator setup secret during the cooldown. Completion was already blocked by the per-ticket/account checks, but the setup endpoint should honor the same account lockout policy.
- Added the account cooldown check to enrollment setup after authoritative ticket validation. Previously issued enrollment tickets can no longer bypass the account cooldown to retrieve setup material.
- Source-only commit: `2e1adade1fdf81211120f87e84f7098221a64f49`. No tests, builds, Redis checks, migrations, or runtime checks were run. Phase 1 remains IN PROGRESS.

## Administrator MFA frontend route-state validation (2026-11-29)
- Tightened the MFA page's navigation-state validation to accept only the two supported modes, ENROLLMENT and CHALLENGE. Invalid or missing state now returns to sign-in instead of accidentally attempting the enrollment endpoint with an unsupported mode.
- This is frontend input/state hygiene; backend ticket-purpose validation remains authoritative.
- Source-only commit: `cacf7b7b683fb07c13ea0718f598c3c49cd7fe1c`. No tests, builds, or browser checks were run.

## Phase 1 roadmap status reconciliation (2026-11-29)
- Updated historical roadmap notes that still described the notification outbox and shared Kafka outbox retry/dead-letter work as unimplemented, even though later source increments had completed those items. Marked the old Admin MFA status note as superseded by the newer implementation section.
- The updates preserve the remaining at-least-once delivery caveats and the outstanding local/runtime verification requirements; no acceptance criteria were marked complete.
- Source documentation commit: `129d2e599ec0549d570089ec3a53384bb5727563`. No tests, builds, migrations, or workflows were run.

## Phase 1 refund roadmap chronology cleanup (2026-11-29)
- Clarified older roadmap notes that described the initial refund implementation as lacking a safe retry/resume workflow. Later increments added provider-confirmed-failure ADMIN retry, uncertain-attempt resume with the persisted idempotency key, receipt-based recovery, and the operational recovery runbook.
- Preserved the remaining provider integration, concurrency, and local verification gates; no completion checklist items were marked done.
- Documentation-only source commit: `e698d9883f03fd5abe867e45ce05294006aa9338`. No tests, builds, migrations, or workflows were run.

## Razorpay failed-payment webhook payload validation (2026-11-29)
- Source review found that the signed `payment.failed` webhook path matched the provider order ID but did not validate the event's amount, currency, or provider status before moving a pending local payment to FAILED.
- Unified the captured/failed webhook payload checks: both event types must match the persisted payment amount in exact minor units, the stored currency, and the expected provider status. Amount conversion now rejects any unexpected fractional minor unit rather than silently rounding.
- This is a source-only validation hardening. No webhook fixture tests, builds, provider callbacks, or runtime checks were run; payment webhook acceptance remains pending local verification.
- Source commit: `15aaa2e01c431aef05078664403a3a4bcc8d0882`.

## Failed-payment webhook regression coverage added (2026-11-29)
- Added `PaymentServicePaymentWebhookTest` covering a valid failed-payment webhook and rejection of mismatched amount, mismatched currency, and unexpected provider status. The negative cases assert that the local payment remains PENDING and no PaymentFailed outbox event is emitted.
- Test source commit: `a1d03ed4f839bcf262be0ec8a45291e07ae61c10`. The test was not executed, per the user's instruction; compilation and runtime behavior remain unverified.

- Updated `docs/operations/ADMIN_MFA_ROLLOUT.md` to explicitly state that enrollment setup also honors the account-level failed-code cooldown; this documents the source guard added in commit `2e1adade1fdf81211120f87e84f7098221a64f49`. Documentation-only follow-up; no verification was run.


## Kafka consumer missing-aggregate and envelope validation hardening (2026-11-29)
- Source review found that Order Service claimed an incoming inventory/payment event and then silently committed that claim when the referenced order aggregate was missing. That could permanently discard an event that arrived before its aggregate became visible or during a transient consistency issue.
- Changed the order consumer to throw when the order aggregate is absent. Because the processed-event claim and handler share the same transaction, the claim now rolls back with the failure and the configured Kafka error handler can retry before dead-letter recovery.
- Added explicit event envelope validation in Order Service and Payment Service for event ID, aggregate ID, type, and object payload before claiming. Invalid envelopes now fail rather than being marked processed.
- This is source-only hardening. No tests, builds, Kafka broker checks, database checks, or workflow runs were performed. Retry/DLT behavior and aggregate-ordering assumptions remain pending local verification; Phase 1 remains IN PROGRESS.
- Source commits: `f9595cca890020a3a6babdfe6fa257d74f2252d9` (Order Service) and `9de682cd85fe52a8c8822b5c459bf290a431f374` (Payment Service).

- Added unexecuted Order Service regression-test source for missing aggregate failure and malformed-envelope rejection, alongside the existing duplicate-claim test. Test source commit: `5185bb10f4c214cea3fcf16a42c875cba522abf0`. No tests were run.

## Inventory reservation finalization consistency (2026-11-29)
- Source review found that Product Service silently committed the processed-event claim for an OrderConfirmed event when no inventory reservation existed. It also silently accepted confirmation of a reservation already marked RELEASED.
- Confirmation now fails closed for missing or released reservations, and terminal reservation state mismatches are surfaced rather than silently ignored. A cancellation with no reservation remains a valid no-op because inventory rejection legitimately creates no reservation.
- Added source-level regression tests for missing and released reservation confirmation. Tests were not executed.
- Source commits: `1f5f8f191fb30f6814b39bc1a4594b968f008e34` (listener) and `eb093d23b0a49cb357d6ccd6d8e130d7c0626d9b` (test). No tests, builds, migrations, Docker checks, or Kafka broker checks were run. Phase 1 remains IN PROGRESS.

## Shared outbox per-aggregate publication ordering (2026-11-29)
- Source review found that multiple OutboxRelay instances could use SKIP LOCKED to claim different unpublished events for the same Kafka topic and aggregate concurrently. A later event could therefore be published before an earlier event despite using the same Kafka key.
- Updated the pending-batch query so an event is eligible only when no earlier unpublished event exists for the same topic and aggregate key. Ordering is deterministic by creation timestamp and ID. A dead-lettered predecessor intentionally blocks later events for that aggregate until the predecessor is explicitly replayed or otherwise operationally resolved.
- This preserves per-aggregate publication order across relay instances while retaining independent processing for different aggregates. At-least-once duplicate publication remains possible if Kafka accepts an event and the process fails before marking it published.
- Source commit: `61f3c5009bc21554987be28f53f9b41faced5def`. No tests, builds, database checks, Kafka checks, or workflows were run. SQL behavior and concurrent multi-relay behavior require local verification; Phase 1 remains IN PROGRESS.
- Follow-up source review corrected the native query aliases to avoid using a potentially reserved SQL keyword. This was a source correction only; no SQL execution or verification was performed. Commit: `a1aa275c4e46fcaaccb7f58b240b819dc6e02577`.

## PaymentRequested event payload validation (2026-11-29)
- Payment Service now validates that the event aggregate ID matches payload orderId, customer ID/email are present and bounded, payment method is COD or RAZORPAY, currency is INR, and amount is positive and within the payments DECIMAL(12,2) range before creating a payment record or checkout command.
- Added source-level regression tests for aggregate mismatch, unsupported currency, and excessive amount. Tests were not executed.
- Source commits: `53453e00d56b34b339002ffdd28e9869a6c9768f` (listener validation) and `8a63e30aa67b7b9c66727c0ef025e5823233d0c8` (test source). No tests, builds, migrations, provider calls, or workflows were run. Phase 1 remains IN PROGRESS.

## Payment checkout event identity validation (2026-11-29)
- Hardened the dedicated PaymentCheckoutRequested consumer to require a non-null object payload, bounded event and aggregate identifiers, and an exact match between the Kafka aggregate ID and payload orderId before loading payment state or calling the provider.
- Added unexecuted regression-test source for aggregate/payload mismatch and non-object payload rejection. These cases assert that payment/provider/outbox dependencies are not touched.
- The provider call remains outside the database transaction; the existing receipt-based retry recovery and post-call locked state check are unchanged. Concurrent duplicate delivery may still issue overlapping provider calls before event claim; correctness continues to rely on the provider receipt lookup/uniqueness behavior and requires integration verification.
- Source commit: `68c524462146ac84d6db2f8eecd4676556903dac`; test source commit: `f0d315e00f21fd299e5a864e5f81814a0d5e9a17`. No tests, builds, provider calls, database checks, or workflows were run. Phase 1 remains IN PROGRESS.

## Explicit Compose deployment configuration (2026-11-29)
- Removed silent fallback values for MySQL root/service passwords, `APP_ENV`, and `PAYMENT_PROVIDER`; Compose now fails interpolation when these required values are absent.
- Added explicit `APP_ENV=development` to the local-only `.env.example`. The example credentials remain development-only and must be replaced before deployment. This checks presence, not password strength or production secret-manager policy.
- No Compose rendering, container startup, database checks, builds, or workflows were run. Production environment review remains pending; Phase 1 remains IN PROGRESS.
- Source commits: `720dee18131ff31d901e58dad61075d6c25ed9b6` (Compose), `9a2aa78a979858b6266a24c8353094e4650042b9` (.env.example), `476f3f934c148a3aaa5840bff888c841468292f0` (network security documentation).

## Payment provider fail-closed startup policy (2026-11-29)
- Removed the implicit mock-provider fallback: `PAYMENT_PROVIDER` is now required by Payment Service configuration and constructor injection, and the mock provider bean is created only when `app.payment.provider=mock` is explicitly selected.
- Payment Service now requires explicit `APP_ENV` configuration. Startup rejects mock-provider mode or mock-payment enablement outside `development`; mock completion remains disabled unless explicitly enabled as well.
- Docker Compose passes the required `APP_ENV` to Payment Service. Payment Service database password no longer falls back to a committed development value.
- Updated webhook test fixtures for the environment-aware constructor and added regression-test source proving production configuration rejects mock mode. Tests were not executed.
- Source commits: `6522dbb396398d66e12a6d0571527444653dcb9b` (configuration), `8f771777e8ebc566ae8f5227c18c5cc8a9e76e55` (mock bean condition), `53717c6a89a9de8b7f287933a54e0f6a7b255dc7` (startup guard), `d912ecf4cae32fc4e80042c01e9a2097cf059b4d` (controller property), `d5efc65c9dfd244b4cd2881659b39dbdc47055b3` (Compose), `852a56df943944954b9ccabc5616abf268e2ef4e` and `69fefe4f928619efd69619baa1f2955bd52c25f7` (test source).
- No tests, builds, migrations, Docker checks, provider calls, or workflows were run. Production mode wiring and mock-mode rejection require local verification; Phase 1 remains IN PROGRESS.


## OAuth linked-identity account binding (2026-11-29)
- Source review found that the OAuth success callback re-looked up the ShopSphere account by the provider's current email attribute after the provider+subject identity had already been resolved. For an existing linked identity whose provider email changed, this could select a different local account by email rather than the account actually linked to that provider subject.
- Updated the success callback to require an OAuth authentication token, extract the stable OIDC subject or OAuth provider ID, and resolve the local account through the existing provider+subject mapping. It supplies no email to this lookup, so an unlinked identity fails closed; the returned local account must still be enabled and locally email-verified before a token or admin MFA ticket is issued.
- Added regression-test source for a linked provider subject whose current provider email differs from the linked ShopSphere account email. The test asserts that the local linked account is used. Test source has not been executed.
- Source commit: `4c3d39a5db416e3e3dffd8af723ea5ddf64a7989`; test source commit: `a0de9d2a64920e07994b8e6003bce517d83341a8`.
- No tests, builds, migrations, OAuth provider calls, Docker checks, or workflows were run. Validate Google OIDC and Facebook linked-account flows locally before activation; Phase 1 remains IN PROGRESS.


## Checkout idempotency replay consistency (2026-11-29)
- Source review found that a checkout retry with an already-cleared cart returned the existing order for the same idempotency key without comparing the retry's payment method or delivery selection/address to the immutable order snapshot.
- The empty-cart replay branch now compares normalized payment method, delivery selection, and all customer-supplied delivery address fields before returning the existing order. A mismatch raises the existing idempotency conflict response. The verified delivery phone is intentionally not compared because it is sourced from the user profile, not the checkout request.
- Added source-level regression tests for unchanged replay, changed payment method, changed address, missing address, and pickup/delivery mismatch. Tests were not executed.
- Source commit: `8652439538a573ab6d51370e55cb9b7aee95c3ce`; test source commit: `bd4177f2e62b74db3a279f8a92c78a1fb1d52264`.
- No tests, builds, migrations, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Payment order-event aggregate binding (2026-11-29)
- Source review found that Payment Service used the payload `orderId` from `RefundRequested` without requiring it to match the event aggregate ID. A malformed or misrouted event could therefore direct refund handling at a different order than the event key identified.
- Payment Service now validates exact aggregate/payload order-ID equality for PaymentRequested, RefundRequested, OrderConfirmed, and OrderCancelled before claiming the processed-event ID. Refund execution and notification order references use the validated aggregate ID.
- Added source-level regression-test cases for mismatched RefundRequested rejection before event claim/provider-side effects and for valid refund routing by aggregate ID. Tests were not executed.
- Source commit: `afd92e53fc341707a60ad9dbda3a9d2a213697f3`; test source commit: `94a0e29d57c2bdba05469fe7ee1b5d21b7c5676e`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Payment order-notification recipient validation (2026-11-29)
- Follow-up review found that OrderConfirmed/OrderCancelled events with a missing email were silently marked processed and skipped, permanently dropping the customer notification.
- Payment Service now requires a nonblank customer email within the database field limit before claiming these order events. Notification handling fails closed rather than silently returning if the recipient is missing.
- Added source-level regression coverage for rejection before event claim and successful enqueue to the validated recipient. Tests were not executed.
- Commits: `73a0f6f12a46d0e0eda05892de98d7325fe4baf9`, `6d856c2f3f84ca07a8f5c2307a26c5789212f51d`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Order saga incoming-event validation (2026-11-29)
- Review found Order Service trusted the envelope aggregate ID while applying incoming inventory/payment events without requiring the payload `orderId` to match. PaymentInitiated also accepted missing provider checkout references, and PaymentSucceeded accepted a missing local payment reference.
- Order Service now validates exact aggregate/payload order identity for supported inventory/payment saga events before claiming the processed-event ID. PaymentInitiated requires provider order ID, key ID, INR currency, and a positive supported amount; PaymentSucceeded requires a bounded payment ID.
- Added source-level regression tests for mismatched inventory aggregate, incomplete PaymentInitiated, and missing PaymentSucceeded payment reference. Tests were not executed.
- Commits: `cb222c510c1a2100918e0fd7573e3881f68e7ea8`, `a664d2e151041c937be87aba7bb9602570bfb97b`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Payment checkout-to-order amount binding (2026-11-29)
- Follow-up review found PaymentInitiated validated its amount format and INR currency but did not compare them with the locked order's authoritative total and currency before moving the order to AWAITING_PAYMENT.
- Order Service now requires the event amount and currency to equal the persisted order total/currency and requires the order to use RAZORPAY before accepting the checkout reference.
- Added regression-test source for mismatched amount rejection and matching amount acceptance. Tests were not executed.
- Commits: `563bb09aa95cc2fa8ad037ffdde8134bc1e9d344`, `8d8ab1806ce4fd69884a52ef0cd1c4fa89e8a645`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Order payment-method transition enforcement (2026-11-29)
- Review found Order Service accepted PaymentAuthorized for any pending order and PaymentSucceeded/PaymentFailed for any pending or awaiting order, without checking that the event type matched the order's chosen payment method.
- Order Service now accepts PaymentAuthorized only for COD orders and PaymentInitiated/PaymentSucceeded/PaymentFailed only for Razorpay orders. Rejection occurs after the aggregate lock and before any state transition; the transactional processed-event claim rolls back on failure.
- Added regression-test source for a PaymentSucceeded event targeting COD and PaymentAuthorized targeting Razorpay. Tests were not executed.
- Commits: `afde13a05086c788e2a978ba676527f534b34629`, `d47c32081ef17ecdc61a3ab5ef2c30cbcc539ac4`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Inventory event aggregate binding (2026-11-29)
- Product Service previously validated the event envelope but did not require the payload `orderId` to match the event's authoritative `aggregateId` for OrderPlaced, OrderConfirmed, and OrderCancelled.
- Added exact aggregate/payload binding before the processed-event claim and before inventory reservation/finalization logic. Invalid messages fail before claiming an event or touching inventory.
- Added regression-test source for mismatched OrderPlaced aggregate/payload identity. Test not executed.
- Commits: `b99b8f355dfd962f26f937723d325d700d7f4e6c`, `a6f4d483070f4fd9493941ef73c01050c3d66ac6`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Payment checkout null-envelope handling (2026-11-29)
- PaymentCheckoutCreationListener dereferenced `event.type()` before checking whether Jackson had deserialized a JSON `null` envelope. Such a message caused an uncontrolled NullPointerException rather than the listener's explicit malformed-event rejection.
- Added a null-envelope guard before type dispatch and regression-test source confirming no provider, repository, processed-event, or outbox interaction occurs. Test not executed.
- Commits: `58d328510664615ea681330565fc069cd8a4d8cc`, `cdf069b40ac66d8039f3aa75476f5b002e86ab8e`.
- No tests, builds, migrations, provider calls, database checks, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.


## Reservation-expiry duplicate confirmation prevention (2026-11-30)
- Source review found that an `InventoryReservationExpired` event for an already-confirmed order caused Order Service to publish a second `OrderConfirmed` event.
- The original payment-success transaction has already durably emitted the canonical confirmation event. Re-publishing from the expiry path could cause duplicate downstream notification or other confirmation side effects.
- Changed the confirmed-order expiry branch to leave confirmation publication to the original event; cancelled and pending-payment handling remain unchanged.
- Added regression-test source asserting an already-confirmed order produces no additional outbox event when its reservation-expiry event is handled.
- Source commit: see the current PR branch history. Test source is not executed.
- No tests, builds, migrations, Docker checks, provider calls, or workflows were run. Phase 1 remains IN PROGRESS.


## Per-order payment checkout coordination (2026-11-30)
- Source review identified that duplicate `PaymentCheckoutRequested` deliveries could overlap between the initial payment snapshot and the provider call. Receipt lookup helps recover ambiguous provider responses, but a lookup-then-create sequence alone does not serialize concurrent consumers.
- Added a short-lived Redis lease keyed by order ID before provider I/O. The current source uses a 60-second TTL. A competing delivery fails immediately without claiming the event or calling the provider; Kafka redelivery/error-handler backoff is responsible for retrying it.
- Provider I/O remains outside a database transaction. Lease release uses an atomic compare-and-delete script bound to the lease token, so one worker cannot delete another worker's lease. The lease expires automatically after 60 seconds if a worker crashes.
- Added regression-test source for the competing-delivery fast-fail path, asserting that the competing delivery does not call the provider or claim the event. Test not executed.
- Source commit: `6cde1e6623cc2a107de79205fc2be74bea5398e1`; test source commit: `a6217b065066452a495fa2f23ac0d1415794341d`.
- Redis outage behavior, multi-instance lease behavior, lease expiry during provider calls, Kafka retry/backoff policy, and Razorpay integration remain unverified. No tests, builds, migrations, provider calls, Docker checks, or workflows were run. Phase 1 remains IN PROGRESS.

## Unknown-account login timing hardening (2026-11-30)
- Review found that login for a nonexistent email returned before BCrypt verification, while a known email incurred password-hash verification. Although both paths returned the same error text, the timing difference could help enumerate accounts.
- `AuthService` now creates a process-local dummy BCrypt hash at service initialization and verifies the submitted password against it when the email lookup returns no account. The response remains the same generic `Invalid email or password` error. No persistent dummy credential or secret is stored.
- Updated the registration privacy test for dummy-hash initialization and added `AuthServiceLoginTimingTest` to assert unknown-account requests perform password verification.
- This reduces a direct timing oracle but does not promise perfectly constant response time. No migration or API contract change.
- No tests, builds, local verification, or GitHub Actions were run, in accordance with the project instruction. Phase 1 remains IN PROGRESS.

## Payment administration gateway routing (2026-11-30)
- Cross-service routing review found that Payment Service exposes ADMIN-only payment/refund reconciliation and notification-outbox endpoints under `/api/admin/**`, but the API gateway only proxied `/api/payments/**` and webhook paths to Payment Service. Those admin operations therefore returned the gateway's default 404 when accessed through the frontend/gateway.
- Added an explicit `/api/admin/**` Nginx location that proxies to Payment Service and preserves the existing request metadata headers. The Payment Service security chain still requires `ROLE_ADMIN`; the route itself adds no authorization bypass.
- No database migration or API contract change. Nginx config validation and end-to-end routing checks have not been run. No tests, builds, or GitHub Actions were run. Phase 1 remains IN PROGRESS.


## Authentication rate-limit trusted-ingress identity (2026-11-30)
- Source review confirmed the User Service's Redis auth limiter keyed only on the socket peer. In the Docker topology every browser request arrives through the same gateway container, so the application-level login/OTP bucket could be shared by all customers instead of partitioned by visitor.
- Added an explicit AUTH_RATE_LIMIT_TRUST_CLOUDFLARE_IP setting (default false). The supplied Compose topology enables it for User Service because gateway and user-service are the only members of the dedicated gateway_user ingress network. The gateway explicitly preserves CF-Connecting-IP; the frontend proxy already forwards the Cloudflare visitor header.
- The interceptor validates a non-empty trusted header as an IP literal without DNS resolution, hashes the normalized address for Redis key material, falls back to the socket peer when the header is absent, and rejects malformed non-empty trusted values with HTTP 400. When the opt-in setting is false, forwarded headers are ignored.
- Added regression-test source for trusted-header use, spoofed-header rejection when trust is disabled, and malformed-header rejection. Tests were not executed.
- No database migration or API contract change. This contract is valid only when Cloudflare overwrites the header, production traffic reaches the gateway exclusively through the trusted tunnel, and service ports are not publicly exposed. Compose/Nginx/runtime topology and rate-limit behavior remain unverified. No tests, builds, or GitHub Actions were run; Phase 1 remains IN PROGRESS.

- Gateway rate-limit key hardening: Nginx now falls back to the socket peer address when CF-Connecting-IP is absent, preventing an empty-key request from bypassing Nginx request accounting. This fallback is intentionally coarse behind a local frontend proxy; production still requires Cloudflare visitor metadata. Nginx syntax/runtime validation was not run.


## Payment lifecycle mapping and webhook source hardening (2026-11-30)
- Added `docs/operations/PAYMENT_LIFECYCLE.md`, documenting the current order/payment/refund states, online Razorpay sequence, COD sequence, webhook handling, expiry/cancellation races, late-capture compensation, outbox/deduplication behavior, operational boundaries, and the current absence of an explicit event schema-version field.
- Linked the lifecycle map from `docs/operations/PAYMENT_RECOVERY_RUNBOOK.md`.
- Added unexecuted regression-test source for valid captured webhooks, capture after an out-of-order failure, and a delayed failure after capture; these verify the intended monotonic payment transition behavior when the user later runs the suite.
- Source inspection found a literal escaped newline in PaymentEventListener's amount-bound condition, which would prevent Java compilation. Replaced it with a real newline. No build was run, so compilation is not claimed as verified.
- No migration or API contract change. Tests, builds, provider sandbox, webhook delivery, and end-to-end saga behavior remain unverified. Phase 1 remains IN PROGRESS.


## Kafka event schema-version contract (2026-11-30)
- Added `schemaVersion: 1` to newly serialized transactional outbox envelopes and extended the shared `EventEnvelope` record with a version field.
- For backward compatibility, an absent version is normalized to version 1, preserving already-persisted outbox payloads and Kafka messages that are still in flight. A five-argument constructor remains available for existing source callers.
- Order, Product inventory, Payment order-event, and Payment checkout consumers now reject unsupported explicit schema versions before claiming event IDs or applying side effects.
- Added unexecuted test-source coverage for unsupported-version rejection and legacy messages with no version field.
- Updated `docs/operations/PAYMENT_LIFECYCLE.md` with the version-1 contract and forward-version rollout rule.
- No database migration or topic change. Mixed-version deployment, Jackson compatibility, Kafka replay, and end-to-end consumer behavior have not been verified. No tests/builds/CI were run; Phase 1 remains IN PROGRESS.

## JWT session-version durability hardening (2026-12-01)

- Review identified that Redis AOF's default `appendfsync everysec` can lose a recently acknowledged token-version increment after abrupt host failure. That could make an old token version match again after recovery.
- Active `docker-compose.yml` now configures `appendfsync always` and explicitly sets `maxmemory-policy noeviction`; AOF persistence and the named Redis data volume remain enabled.
- Added `docs/security/SESSION_LIFECYCLE.md` with the access-token policy, Redis version contract, fail-closed behavior, durability/restore requirements, acceptance checks, and interview explanation. Linked it from `docs/operations/NETWORK_SECURITY.md`, the root README, and the interview guide.
- No Java behavior, API contract, or database migration changed. Synchronous fsync trades write latency for stronger acknowledged-write durability. Production must provide equivalent durable, non-evicting Redis semantics.
- Compose rendering, Redis restart/AOF recovery, Redis outage, and multi-service revocation checks were not run. No tests, builds, provider calls, or GitHub Actions were run. Phase 1 remains IN PROGRESS.


## 2026-12-06 — Product administration HTTP authorization
- Added explicit ADMIN request matchers for the product admin route family and legacy product-create endpoint, ordered before the public catalogue GET matcher.
- Added MockMvc test source for anonymous/customer admin-route denial and preservation of public catalogue browsing.
- No tests/builds were executed. Phase 1 remains in progress pending full local verification.


## 2026-12-06 — Admin MFA route and shared outbox gateway routing
- Added HTTP- and controller-level ADMIN checks to recovery-code regeneration; ticket-based enrollment/challenge endpoints remain public by design.
- Added MockMvc source tests for anonymous and CUSTOMER access denial. Tests were not run.
- Added service-qualified Nginx routes for shared Kafka outbox dead-letter inspection/replay across Order, Product, User, and Payment databases; preserved the legacy Payment route. Updated the recovery runbook with the new routes.
- Nginx syntax and runtime routing remain unverified. No builds, tests, migrations, or workflows were run. Phase 1 remains IN PROGRESS.


## 2026-12-06 — Cross-service endpoint authorization inventory
- Added `docs/security/ENDPOINT_AUTHORIZATION_MATRIX.md` covering the route families and their source-level security boundaries across all services, including the shared outbox routes.
- Linked the matrix from the README. Runtime negative-access, ownership, webhook, and gateway tests remain pending. No tests/builds were executed.


## 2026-12-07 — Versioned administrator MFA encryption-key rotation
- Added forward-only Flyway V9 columns for active and pending MFA secret key versions; backfilled existing ciphertext as version 1. V8 remains unchanged.
- Added a versioned AES-256-GCM keyring with an active key version and retained historical keys. Existing `ADMIN_MFA_ENCRYPTION_KEY` configuration maps to version 1 for backward compatibility.
- Pending enrollment secrets rotate on resumed enrollment; active secrets rotate after successful TOTP verification. Dormant accounts and recovery-code-only logins may continue to require old keys; no bulk re-encryption job is included.
- Added `docs/security/ADMIN_MFA_KEY_ROTATION.md` and source-level cryptography tests. No tests/builds/migrations/deployments were executed. Production rotation and old-key retirement remain unverified; Phase 1 remains IN PROGRESS.


## 2026-12-07 — Administrator MFA QR enrollment
- Added ZXing core QR encoding to User Service and generate an SVG QR from the short-lived TOTP provisioning URI. SVG path geometry is generated from the QR matrix; no external QR service receives the enrollment secret.
- Extended the no-store enrollment response with the QR SVG and updated the frontend to display it while retaining the manual Base32 key and otpauth URI fallback.
- Added source tests for valid TOTP QR SVG generation and rejection of non-TOTP provisioning URIs. Tests/build/dependency resolution have not been run. Phase 1 remains IN PROGRESS.

 
## 2026-12-07 — Authenticator replacement lifecycle
- Added a self-service replacement flow that is available only to an ADMIN with a completed MFA-authenticated JWT and a fresh, non-replayed TOTP from the currently enrolled factor. Recovery codes cannot authorize factor replacement.
- The service issues a purpose-bound, five-minute REPLACE ticket after reauthentication. The replacement enrollment secret is encrypted as a pending secret and expires after ten minutes. Repeated setup requests reuse the same unexpired pending secret.
- The old active authenticator remains valid until the new factor successfully verifies a TOTP code. Successful confirmation atomically activates the new secret, invalidates every previous recovery code, creates a new one-time recovery-code set, consumes the ticket, and returns a refreshed admin JWT.
- Added ADMIN-only route authorization for ticket issuance, public-at-HTTP-layer ticket endpoints with ticket-purpose validation, and negative route-security test source for anonymous/CUSTOMER callers.
- Updated the Admin Security UI with current-factor reauthentication, QR/manual setup, new-factor confirmation, and an acknowledgement gate before replacing the frontend admin session.
- Added route authorization inventory and rollout documentation. No tests/builds/migrations/browser checks were run. Operator-assisted dual-control recovery remains open; Phase 1 remains IN PROGRESS.


## Automated CI evidence — 2026-12-08

Repository-side verification was checked against PR #2 head commit `45d661538351043bb99164d92852bc268f6618d9`.

- GitHub Actions workflow run [48012017999 — ShopSphere CI](https://github.com/itspro666/ShopSphere/actions/runs/48012017999) completed successfully.
  - `verify`: completed / success (workflow command: `mvn -B -ntp clean verify`).
  - `frontend`: completed / success (workflow commands: `npm ci`, `npm run lint`, `npm run build`, and `npm audit --omit=dev --audit-level=high`).
- GitHub Actions workflow run [48012017987 — ShopSphere Deployment Config](https://github.com/itspro666/ShopSphere/actions/runs/48012017987) completed successfully.
  - `validate-compose-and-nginx`: completed / success.
- These are GitHub-hosted CI results for the recorded commit. They do not establish local Windows execution, live MySQL/Redis/Kafka behavior, Razorpay/Meta provider callbacks, migration application, production ingress behavior, or full end-to-end browser checkout.
- No workflow was manually dispatched or rerun during this review. No migrations, production operations, or local-machine actions were performed.
- PR #2 remains open and draft; its base remains `docs/implementation-roadmap`. Phase 1 remains IN PROGRESS because the remaining runtime, provider, migration, and operational acceptance checks are not satisfied.

## Automated CI evidence — current PR head (2026-12-08)

The current PR #2 head was independently resolved from the GitHub pull request metadata as `58bd5377002e00246d853d67b7e271777a7abd03`. The following automatically triggered push workflows completed successfully for that exact commit:

- [ShopSphere CI run 48020557844](https://github.com/itspro666/ShopSphere/actions/runs/48020557844): both jobs completed successfully.
  - Backend `verify` job: `mvn -B -ntp clean verify` completed successfully.
  - Frontend job: locked dependency install, ESLint, TypeScript/Vite production build, and production dependency audit completed successfully.
- [ShopSphere Deployment Config run 48020557913](https://github.com/itspro666/ShopSphere/actions/runs/48020557913): `validate-compose-and-nginx` completed successfully, including Compose topology and Nginx configuration validation.

These results supersede the earlier evidence entry above for commit `45d6615...` when describing the current branch head. They are GitHub-hosted CI only. They do not prove Windows execution, live Docker service startup, applied Flyway migrations, external Razorpay/Meta callbacks, production Cloudflare ingress, secret-manager configuration, or full browser checkout. No workflow was manually dispatched or rerun. PR #2 remains open and draft, with base `docs/implementation-roadmap`; Phase 1 remains IN PROGRESS.

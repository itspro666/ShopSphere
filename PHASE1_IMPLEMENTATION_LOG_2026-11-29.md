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

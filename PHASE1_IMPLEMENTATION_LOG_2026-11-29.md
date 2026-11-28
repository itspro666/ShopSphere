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

## Shared generic Kafka outbox — still open

The common `OutboxEvent` currently persists only `attempts` and `published_at`; `OutboxRelay` holds row locks while waiting for Kafka and immediately retries failures. A safe retry/dead-letter implementation requires coordinated forward-only migrations for every service database that owns `outbox_events`.

Do not add fields to the shared JPA entity until every service's migration baseline and migration version are established. The repository review has not yet identified the complete migration locations for all service databases. This is a deliberate safety hold, not a completed feature.

## Verification

- No unit/integration tests, builds, migrations, or runtime checks were run.
- No GitHub Actions workflow was manually triggered or rerun.
- The new code remains unverified and must be checked locally on the user's Windows machine.
- Phase 1 remains **IN PROGRESS**.

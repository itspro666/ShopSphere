# ShopSphere Payment and Notification Recovery Runbook

## Purpose and operating rules

Read [PAYMENT_LIFECYCLE.md](PAYMENT_LIFECYCLE.md) first for the current checkout/payment/refund state map. Use this runbook only for an authorized operator investigating a payment, refund, or notification that appears stuck. The endpoints described below are ADMIN-only. They are operational controls, not normal customer checkout actions.

- First inspect the order and payment in the provider dashboard and ShopSphere records. Compare order ID, provider order/payment/refund IDs, amount, and currency.
- Never mark a payment captured or a refund processed manually in the database.
- Do not create a second refund because the first request appears slow or uncertain.
- Provider lookups and reconciliation can take time. Do not repeatedly click retry/reconcile while a request is still in progress.
- Preserve provider event IDs, timestamps, receipts, and ShopSphere order IDs in the incident record. Never record API secrets, signatures, card data, or full customer credentials.
- If provider evidence is ambiguous, stop and escalate for manual investigation. The implementation is intentionally fail-closed.

## Payment reconciliation

### When to use

Use payment reconciliation only for a Razorpay payment in local `PENDING` or `FAILED` state with a provider order ID, when the provider dashboard indicates a possible captured payment that ShopSphere has not recorded.

### Endpoint

`POST /api/admin/payments/{orderId}/reconcile`

The service fetches provider payment attempts for the persisted Razorpay order without holding a database transaction or payment row lock. It proceeds only when exactly one captured attempt matches the expected provider order ID, amount in minor units, and currency. It then locks and rechecks the local payment before recording CAPTURED, writing an audit entry, and publishing `PaymentSucceeded` through the outbox.

Expected safe outcomes:

- No captured attempt: local state remains unchanged.
- Exactly one matching captured attempt: reconciliation may update the payment; order processing continues asynchronously.
- Multiple captured attempts, mismatched identity/amount/currency, or a concurrent state change: the request fails closed and requires manual investigation.
- Already CAPTURED locally: no second capture transition is applied.

Review the audit trail:

`GET /api/admin/payments/{orderId}/reconciliation-audit`

Do not reconcile COD/mock payments or a payment without a Razorpay provider order ID.

## Refund investigation and recovery

### Inspect refund cases

`GET /api/admin/payments/refunds`

This lists recent refund cases in operational states. Use the order ID to inspect the audit history:

`GET /api/admin/payments/refunds/{orderId}/audit`

Compare the local refund status and provider refund ID with the Razorpay dashboard. A locally submitted refund is not proof that the provider has completed it; wait for authoritative provider state/webhook or reconcile it.

### Reconcile an existing refund

`POST /api/admin/payments/refunds/{orderId}/reconcile`

Use this to fetch the provider's current refund state and validate refund ID, payment ID, amount, currency, and the persisted attempt receipt before applying the state locally.

For an uncertain request with no provider refund ID, the service searches refunds for the payment and matches the receipt derived from the persisted idempotency key. It accepts exactly one match. Zero or multiple matches are not guessed: stop and investigate. If no refund is found, use the uncertain-resume procedure only after reviewing the provider state and incident evidence.

### Resume an uncertain refund request

`POST /api/admin/payments/refunds/{orderId}/resume`

Use only when the local refund is still `PENDING`, has no provider refund ID, and has a persisted idempotency key. Resume reuses that same key and receipt; it must not create a new attempt. Before using it, check the provider dashboard and reconcile/search by the expected receipt to avoid duplicating a request whose provider response was lost.

### Retry a provider-confirmed failed refund

`POST /api/admin/payments/refunds/{orderId}/retry`

Use only after reconciliation has established a provider refund status of terminal `FAILED`. The service fetches the existing refund again and refuses retry unless the provider currently confirms `failed`. A retry creates a new idempotency key/receipt pair and records an audit entry. Do not use retry for PENDING, missing, unknown, or ambiguous provider outcomes.

### Refund webhook expectations

The Razorpay webhook endpoint is:

`POST /api/webhooks/razorpay`

The configured Razorpay webhook must include `refund.created`, `refund.processed`, and `refund.failed` (along with the payment events required by the deployment). The handler validates the signature and event ID and applies duplicate-safe state transitions. A successful HTTP response means the event was accepted for processing, not that every downstream order/refund action has completed.

## Notification outbox dead letters

The payment service exposes ADMIN-only dead-letter operations:

- `GET /api/admin/notifications/outbox/dead` — inspect dead-letter metadata. The response excludes recipient addresses, subjects, and message bodies.
- `POST /api/admin/notifications/outbox/{id}/replay` — requeue one DEAD item for another delivery attempt.

Replay can send a duplicate email if the original provider accepted the message but ShopSphere failed before recording the SENT state. Before replay, inspect the order/payment state and any available delivery-provider evidence, then record the operator and reason in the incident process. Replay is not exactly-once delivery.

## Kafka outbox dead letters

Shared outbox administration is ADMIN-only and operates on the service whose database owns the event. Inspect the service's dead-letter list before replaying. Replay is explicit and may republish an event; downstream consumers must remain idempotent. Do not replay an event merely because its downstream effect is not immediately visible. Confirm the original event, aggregate, and consumer state first.


### Delivery retry and ordering behavior

- The notification dispatcher claims one due row at a time using a database row lock with `SKIP LOCKED`, then performs provider I/O outside the transaction. A claim moves the row to `SENDING` and sets a ten-minute retry deadline. If a worker stops after claiming, the due-row query includes `SENDING`, so another dispatcher can reclaim it after that deadline.
- Failed delivery attempts use exponential backoff beginning at 30 seconds and capped at six hours. The eighth failed attempt moves the notification to `DEAD`. Replay resets the attempt counter and error metadata and makes the row immediately due. The dispatcher processes at most 20 rows per scheduled invocation.
- Successfully sent notification records are retained for 30 days by default and purged by the daily 03:30 scheduled retention job. Configure retention to at least one day. This is a metadata-retention policy, not a delivery guarantee.
- Each notification claim carries a unique ownership token persisted with the row. Completion/failure updates are accepted only while that exact token owns the SENDING row, preventing an expired worker from overwriting a later worker's state. This fencing protects database state but cannot prevent duplicate provider sends when a previous request continues after its lease expires.
- A crash or database failure after the email provider accepts a message but before ShopSphere records `SENT` can result in a duplicate on retry. Delivery is at-least-once, not exactly-once; provider delivery evidence should be checked before replaying a dead letter.

### Shared Kafka outbox delivery behavior

- The shared relay claims batches of up to five events, with a 120-second claim lease, and waits up to eight seconds for each Kafka send acknowledgement. Failed sends use exponential backoff starting at 30 seconds and capped at six hours; the eighth failed attempt is dead-lettered. An expired claim at the maximum attempt count is also moved to `DEAD`.
- Per-topic/per-aggregate ordering is enforced: an earlier unpublished event blocks later events for that same topic and aggregate, including while the earlier event is dead-lettered. Resolve or deliberately replay the predecessor before expecting later events for that aggregate to progress.
- Kafka publication and marking the database row as published are separate operations. A crash after Kafka accepts an event but before the database records `published_at` can cause redelivery. Consumers must use event-ID idempotency and operators must treat replay as potentially duplicating downstream delivery.

## Incident checklist

1. Record ShopSphere order ID, payment ID, provider order/payment/refund IDs, current local statuses, and timestamps.
2. Inspect the provider dashboard for the exact order/payment/refund and compare amount/currency/receipt.
3. Use read-only case/audit endpoints first.
4. Choose only the matching safe operation: payment reconcile, refund reconcile, uncertain resume, provider-confirmed failed retry, or notification replay.
5. Re-read the case and audit trail after the operation. Allow asynchronous outbox/Kafka processing to complete before deciding the operation failed.
6. If any provider identity, amount, currency, receipt, status, or attempt key is ambiguous, stop. Do not mutate database rows or create a new provider attempt manually.
7. Record the result, operator, evidence, and any follow-up action without including secrets or sensitive customer data.

## Verification status and deployment prerequisites

This document describes the current source-level operational endpoints. The implementation has not yet been verified locally or against a Razorpay test account. Before production use:

- Run the project's planned unit and integration tests on the user's Windows environment.
- Verify ADMIN authorization and negative customer-access cases at runtime.
- Exercise duplicate/out-of-order webhooks, provider timeouts, ambiguous refund submission, reconciliation races, and notification replay behavior in a test environment.
- Confirm the production Razorpay webhook URL, secret management, event subscriptions, alerting, and operator access policy.
- Ensure the deployed application and database migrations match the reviewed branch.

Until those checks are complete, treat these procedures as implementation documentation, not proof of production readiness.

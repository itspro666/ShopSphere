# ShopSphere Payment Lifecycle

## Scope and source of truth

This document describes the payment and order behavior currently implemented in the source tree. It is an operational map, not evidence that the provider integration, migrations, or distributed workflows have passed runtime verification.

The current storefront uses INR and supports two payment methods:

- `COD`: Cash on Delivery. No payment-provider checkout is created.
- `RAZORPAY`: Online checkout through a Razorpay provider order.

The browser may initiate checkout and submit a provider callback, but only the Payment Service may transition a Razorpay payment to `CAPTURED`. A browser response alone is never authoritative.

## Order and payment states

### Order states used by the checkout saga

| State | Meaning | Normal next states |
| --- | --- | --- |
| `PENDING_INVENTORY` | Order persisted; inventory reservation is pending. | `PAYMENT_PENDING`, `CANCELLED` |
| `PAYMENT_PENDING` | Inventory reserved; payment initiation is in progress. | `AWAITING_PAYMENT`, `CONFIRMED`, `CANCELLED` |
| `AWAITING_PAYMENT` | Razorpay order created and checkout details attached. | `CONFIRMED`, `CANCELLED` |
| `CONFIRMED` | Payment accepted (or COD authorized) and order confirmed. | No customer cancellation transition in the current flow. |
| `CANCELLED` | Inventory rejected/expired, payment failed, or eligible COD customer cancellation. | Terminal for the order; late capture is compensated, never reopened. |

### Payment states

| State | Meaning |
| --- | --- |
| `CREATING` | Payment record exists; online provider checkout creation is pending. |
| `PENDING` | Razorpay provider order is attached; payment is awaiting authoritative provider confirmation. |
| `FAILED` | Provider reported a failed attempt. A later signed captured webhook or admin reconciliation may recover a genuine capture. |
| `CAPTURED` | Provider payment is confirmed captured and the provider payment ID is stored. |
| `COD_PENDING` | COD was authorized for order confirmation; no Razorpay payment is expected. |

Refund state is tracked independently:

`NOT_REQUIRED → PENDING → SUBMITTED → PROCESSED`

A provider-confirmed terminal failure ends in `FAILED`. An uncertain `PENDING` attempt is resumed with the same persisted idempotency key; a new attempt is permitted only after the existing refund is provider-confirmed failed.

## Online Razorpay sequence

1. Order Service persists the order and immutable order-line price snapshots, then emits `OrderPlaced`.
2. Product Service reserves inventory and emits `InventoryReserved` or `InventoryRejected`.
3. On `InventoryReserved`, Order Service changes the order to `PAYMENT_PENDING` and emits `PaymentRequested` with order ID, user ID, email, total, currency, and method.
4. Payment Service validates the event envelope, aggregate/payload order ID, method, INR currency, customer fields, and amount bounds. It creates one payment row per order.
5. For Razorpay, Payment Service emits `PaymentCheckoutRequested`. A separate checkout listener serializes same-order provider creation with a short Redis lease, calls the provider outside a DB transaction, then records the provider order and emits `PaymentInitiated`.
6. Order Service validates the amount, currency, provider order ID, and key ID from `PaymentInitiated`, then changes the order to `AWAITING_PAYMENT`.
7. The browser completes Razorpay checkout and posts the callback references to `POST /api/payments/verify`.
8. Payment Service checks the authenticated user's ownership, the persisted provider order ID, the checkout signature, then fetches the payment from Razorpay. It requires matching payment ID, provider order ID, exact minor-unit amount, currency, and provider status `captured`.
9. Provider network I/O occurs without a DB row lock. Payment Service then opens a new transaction, locks the payment, rechecks all mutable identity/amount/currency references and state, sets `CAPTURED`, and emits `PaymentSucceeded` through the transactional outbox.
10. Order Service consumes `PaymentSucceeded`. If the order is still `PAYMENT_PENDING` or `AWAITING_PAYMENT`, it confirms the order and emits `OrderConfirmed`. Product Service finalizes the reservation from that event.

### Provider webhook path

The Razorpay webhook endpoint is `POST /api/webhooks/razorpay`.

- The raw request body is limited to 256 KiB at the gateway and Payment Controller; empty/oversized bodies and signatures that are not exactly 64 lowercase hexadecimal characters are rejected before payment-state processing. The raw request body is checked against the configured Razorpay webhook secret.
- A non-empty provider event ID is required and claimed in the same DB transaction as the payment/refund state change.
- Duplicate event IDs do not repeat state changes or outbox effects.
- `payment.captured` and `payment.failed` validate provider order/payment references, exact minor-unit amount, currency, and expected provider status.
- A signed `payment.captured` event can recover local `FAILED` state because provider events may arrive out of order.
- A later failure event cannot downgrade an already captured payment.
- Refund events `refund.created`, `refund.processed`, and `refund.failed` validate payment ID, amount, currency, refund ID, attempt receipt, and state transition.

Unknown webhook event types are acknowledged after signature/event-ID validation and deduplication; they do not mutate payment state.

## COD sequence

1. Inventory reservation succeeds and Order Service emits `PaymentRequested` with method `COD`.
2. Payment Service creates the payment row and moves it to `COD_PENDING`.
3. Payment Service emits `PaymentAuthorized`.
4. Order Service accepts `PaymentAuthorized` only for an order whose persisted method is COD, confirms the order, and emits `OrderConfirmed`.
5. Product Service finalizes the inventory reservation.

COD does not create a Razorpay provider order and does not use the online verification endpoint.

## Failure, expiry, and cancellation behavior

- **Inventory rejection:** Order Service cancels the order and emits `OrderCancelled`; Product Service has no reservation to release if reservation never succeeded.
- **Inventory reservation expiry before confirmation:** the expiry event cancels orders in `PAYMENT_PENDING` or `AWAITING_PAYMENT` and emits `OrderCancelled` to release inventory.
- **Payment failure:** Order Service cancels an order still in `PAYMENT_PENDING` or `AWAITING_PAYMENT`. If the order has already confirmed, a later failure event does not cancel it.
- **Customer cancellation:** the current customer cancellation method is restricted to COD orders before confirmation. Online-payment cancellation/refund is not exposed through that customer endpoint.
- **Late capture after cancellation/expiry:** Order Service does not reopen the order. It emits `RefundRequested`; Payment Service requires a locally captured payment and starts a full refund using a deterministic per-order idempotency key.
- **Provider timeout or lost response during refund:** the persisted attempt remains `PENDING` with its original key/receipt. Operators reconcile first; uncertain resume reuses the same key. A new key is created only after provider-confirmed `FAILED`.
- **Provider timeout during checkout creation:** Razorpay order creation first searches by the order receipt and searches again after an ambiguous create failure, so a redelivery can recover the existing provider order. Ambiguous or mismatched results fail closed.
- **Browser closes or loses callback:** the signed provider webhook remains an independent confirmation path. If local state remains unresolved, an authorized operator can use payment reconciliation.

## Event contract and delivery guarantees

The shared envelope carries `schemaVersion`, `eventId`, `type`, `aggregateId`, `occurredAt`, and `payload`. New outbox events are written as schema version 1. Consumers reject unsupported versions before claiming or applying an event. For backward compatibility, an older event with no `schemaVersion` is interpreted as version 1; future incompatible event shapes must use an explicit new version and a compatible consumer rollout. Consumers also validate required envelope fields and compare payload `orderId` with the aggregate ID for order-scoped event types. Product Service bounds `OrderPlaced` inventory payloads to at most 20 lines, product IDs of at most 36 characters, and quantities from 1 to 25 before issuing catalogue lookups; invalid lines produce `InventoryRejected` without touching product stock.

- Producers write state changes and outbox events in the same DB transaction.
- Consumers claim event IDs in their DB transaction with the state change, so duplicate delivery is idempotent.
- Outbox ordering is maintained per aggregate; a blocked/dead-lettered predecessor prevents later events for that aggregate from being published until operator replay.
- Kafka retries and dead-letter handling are part of recovery; provider operations must remain idempotent across redelivery.
- Schema version 1 is now explicit for new events. Missing versions are defaulted to version 1 for messages already in Kafka/outbox storage; unsupported explicit versions fail closed. A migration strategy for introducing a future version 2 remains an operational rollout requirement.

## Operational recovery

Use [PAYMENT_RECOVERY_RUNBOOK.md](PAYMENT_RECOVERY_RUNBOOK.md) for the ADMIN-only reconciliation, refund recovery, audit, and dead-letter procedures.

Do not manually set payment/refund status in the database, create a second refund for an uncertain attempt, or treat a browser callback as proof of capture. If provider identity, amount, currency, receipt, event order, or refund attempt is ambiguous, stop and escalate.

## Known implementation/verification boundaries

- The current implementation models a single payment record per order and full-order refunds. Partial refunds and multiple independent successful captures are not supported as normal customer workflows.
- Payment verification, refund submission, webhook handling, and reconciliation have source-level checks and test source, but tests/builds/provider sandbox checks have not been run on this branch.
- The online checkout path, timeout races, cancellation compensation, event ordering, webhook delivery, and provider reconciliation require integration verification before production use.
- Payment state and event lifecycle are documented here; this does not mark Phase 1 complete.

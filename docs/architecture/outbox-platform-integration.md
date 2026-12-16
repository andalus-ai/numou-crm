# ADR: CRM Outbox Platform Integration

- Status: Accepted for the current integration boundary; implementation deferred until a shared transport-neutral contract is available.
- Date: 2026-12-16
- Scope: CRM event persistence and delivery ownership.

## Context

CRM currently writes to its own `crm_outbox` table through `CrmOutboxEventPublisher`. The writer derives tenant ownership from the verified `TenantScopeProvider`, but the table has no claim lease, fencing token, retry schedule, dead-letter state, acknowledgement operation, or broker adapter.

A repository review found a mature outbox-delivery implementation in Numou Queue:

- `QueueOutboxDeliveryPort` defines tenant-scoped claim, acknowledge, retry, dead-letter inspection, and audited replay.
- `QueuePostgresOutboxDeliveryAdapter` uses bounded `FOR UPDATE SKIP LOCKED` claims, per-claim lease tokens, expiry checks, and tenant predicates.
- `QueueOutboxDispatchService` separates database claim/ack operations from transport publishing.
- Queue's outbox schema and delivery behavior are owned by Queue and coupled to its own `queue_outbox`, `queue_audit`, and tenant UUID schema.

The inspected `numou-events` repository is a ticketing/events business capability, not a general event transport. The inspected Notification capability concerns notification delivery, not a generic domain-event outbox. No transport-neutral shared outbox SPI or standalone shared messaging repository was identified in the accessible Numou repositories during this review.

## Decision

1. CRM must retain ownership of its CRM event records and its CRM-specific outbox table.
2. CRM must not depend on Queue's application or PostgreSQL adapter merely to obtain outbox delivery. That would make a CRM bounded context depend on an unrelated queue lifecycle capability and would couple CRM storage to Queue's schema/audit model.
3. Do not copy Queue's relay implementation into CRM. This would create two implementations of the same platform concern and diverge over time.
4. Extract or adopt a transport-neutral shared outbox contract in the platform layer before implementing a CRM relay. The shared contract should define event envelope, tenant context, claim lease/fencing, acknowledgement, retry, dead-letter, and operational metrics. Persistence adapters remain capability-owned or use a shared schema only if ownership is explicitly agreed.
5. CRM's adapter may implement that shared contract against `crm_outbox`, provided it uses the same verified tenant and transaction boundaries and does not introduce a dependency on Queue's domain model.
6. Keep the current producer-only boundary until the shared contract and runtime integration are available. Do not claim delivery guarantees.

## Compatibility gaps to close before a relay

The current CRM table/entity differs materially from Queue's durable event envelope:

| Concern | CRM today | Required before relay |
|---|---|---|
| Event identity | New random row ID; inspected CRM event records expose their own event ID | Persist stable event ID and enforce uniqueness/idempotency |
| Tenant identity | Nullable varchar tenant ID | Validated tenant identifier with explicit legacy reconciliation |
| Event schema | Event type plus Java `toString()` payload | Versioned structured envelope |
| Aggregate identity | Aggregate type only | Aggregate type and stable aggregate ID |
| Correlation/causation | Not represented in the outbox schema | Correlation and causation metadata |
| Delivery state | Boolean `processed` | Lease owner/token/expiry, availability, attempts, terminal state |
| Failure operations | None | Fenced retry, dead-letter, audited replay |
| Delivery proof | No relay or broker integration test | PostgreSQL and transport integration tests |

Do not implement these schema changes as an unreviewed one-shot migration. Define an additive migration and backfill only where event identity and tenant ownership can be derived authoritatively. Preserve historical rows for reconciliation.

## Required shared outbox contract

The platform contract should be transport-neutral and capability-agnostic:

- Envelope: event ID, tenant ID, event type, schema version, aggregate type/ID, occurred-at, correlation ID, causation ID, payload.
- Delivery port: claim bounded batch, acknowledge with fencing token, retry with bounded delay and attempt policy, inspect dead letters, audited replay.
- Worker: transport publisher port only; no direct CRM or Queue domain dependencies.
- Persistence: atomic claim, lease expiry recovery, stable event identity, append-only delivery attempt history or equivalent audit.
- Security: tenant context established from authenticated execution context; tenant predicates and database RLS/constraints where supported.
- Observability: pending age/count, attempts, failures, lease expiry, dead letters, replay, and bounded-cardinality labels.

## Consequences

- CRM remains independently composable and does not pull in Queue.
- Queue's existing implementation becomes a valuable reference implementation, not a dependency to reuse directly.
- A shared platform extraction is a prerequisite for consistent delivery across CRM, Finance, Support, and other capabilities.
- CRM continues to persist events but does not promise broker delivery until the relay, schema migration, transaction boundary, and integration tests are complete.

## Verification performed

Source and repository-tree inspection covered Numou Queue's outbox SPI, PostgreSQL adapter, dispatch service, migrations, and Testcontainers integration tests; CRM's outbox entity, migration, publisher, and representative domain events; and the accessible Numou Events capability. No Maven build or PostgreSQL test was executed as part of this architecture decision.

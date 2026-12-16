# CRM Outbox Delivery Contract

Status: CRM producer persistence is implemented; the shared Numou Core Reliability capability exists, but CRM has not yet been integrated with it and broker delivery is not verified for this repository.

## Current verified behavior

- `CrmOutboxEventPublisher` persists event rows to `crm_outbox`.
- Non-empty batches require the verified CRM `TenantScopeProvider`; tenant ownership is not accepted from event payloads.
- The outbox row is written through the publisher's persistence operation. Atomicity with the aggregate mutation depends on the caller invoking it inside the same reactive transaction/UnitOfWork; this must be verified by an adapter integration test.
- CRM currently contains no active outbox relay, broker producer adapter, retry scheduler, dead-letter handling, or delivery acknowledgement implementation.
- Representative CRM event records expose stable `eventId` values, but the current publisher creates a separate random persistence ID and serializes the event with Java `toString()`. The current storage therefore does not yet provide a durable, versioned event envelope.

Do not advertise end-to-end at-least-once delivery until the shared relay is composed with CRM and its integration tests pass.

## Platform integration decision

See [CRM Outbox Platform Integration ADR](../architecture/outbox-platform-integration.md).

Numou Core (`andalus-ai/numu`) already contains the shared `core/reliability` capability: API, SPI, application relay, and PostgreSQL/Kafka adapter modules. CRM should adopt those contracts rather than create a second relay or depend on Queue's queue-owned schema.

The shared contracts use `BusinessEvent` and `EventEnvelope`; CRM's current `DomainEvent` records must be mapped only after stable identity, event version, tenant metadata, aggregate identity and execution metadata are verified. The Core Reliability artifacts' published Maven coordinates and compatibility with CRM's current parent/BOM must also be confirmed before adding dependencies.

Until CRM has a tested shared-store append path and a deployment-level relay composition, CRM remains producer-only.

## Database support

V7 creates a general pending-row index on `(processed, created_at)`. V19 adds a tenant-leading partial index on `(tenant_id, created_at, id)` for unprocessed rows with a known tenant. The new index is intended for tenant-scoped pending scans and deterministic ordering.

The `tenant_id` column remains nullable and string-typed for compatibility with historical rows. Do not make it NOT NULL or rewrite legacy rows until an authoritative ownership reconciliation is complete. Do not drop the older index until the actual relay query plan and all consumers have been measured.

## Required integration and relay contract

A CRM integration must:

1. Preserve the source event ID as the shared envelope event identity; do not generate a replacement ID during mapping.
2. Map stable event type and schema version, tenant ID from verified scope, aggregate type/ID, occurred-at, correlation and causation metadata, and structured payload.
3. Append through the shared outbox port in the same transaction as the CRM aggregate mutation. Prove commit and rollback behavior with the real reactive transaction manager.
4. Compose the shared relay and transport adapter once per deployment topology; do not start duplicate relay workers against the same stream.
5. Use the shared lease token/fencing, bounded claims, retry policy, and terminal failure handling. Do not hold a database transaction open during network publishing.
6. Preserve tenant identity in the envelope and validate it again at consumer boundaries. Consumers must deduplicate because delivery is at-least-once.
7. Expose pending age/count, publish success/failure, retry, lease expiry and dead-letter metrics without leaking payloads or personal data.
8. Keep payload serialization versioned and structured. Java `toString()` is not a durable cross-version event schema.
9. Provide shutdown behavior, bounded concurrency, backpressure, and operational controls for pause/resume/replay as supported by the shared platform contract.

## Required verification before enabling delivery

- PostgreSQL integration test proving CRM aggregate mutation and shared outbox append commit or roll back together.
- Two-tenant test proving a worker for tenant A cannot claim, publish, or acknowledge tenant B rows.
- Duplicate event ID test proving append/idempotency behavior is deterministic.
- Concurrent-worker and lease-fencing tests, including expired/superseded claims.
- Crash-window tests for failure before publish and after publish but before acknowledgement.
- Retry/dead-letter/replay tests, including poison payload behavior.
- Contract tests for event envelope versioning and consumer idempotency.
- Metrics, deployment topology and operational runbook review.

## Activation boundary

The current CRM module is a producer-side outbox writer only. A host may compose the shared Numou Core relay after it satisfies the contract and shares the verified tenant and transaction boundaries. Do not add a local relay or an implicit broker worker to CRM as a substitute for the platform capability.

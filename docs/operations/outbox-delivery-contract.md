# CRM Outbox Delivery Contract

Status: producer persistence is implemented; broker delivery is not implemented in this repository.

## Current verified behavior

- `CrmOutboxEventPublisher` persists event rows to `crm_outbox`.
- Non-empty batches require the verified CRM `TenantScopeProvider`; tenant ownership is not accepted from event payloads.
- The outbox row is written through the publisher's persistence operation. Atomicity with the aggregate mutation depends on the caller invoking it inside the same reactive transaction/UnitOfWork; this must be verified by an adapter integration test.
- The repository currently contains no outbox polling/claiming relay, broker producer adapter, retry scheduler, dead-letter handling, or delivery acknowledgement implementation. Persisting an outbox row is not proof that an event is delivered.
- Representative CRM event records expose stable `eventId` values, but the current publisher creates a separate random persistence ID and serializes the event with Java `toString()`. The current storage therefore does not yet provide a durable, versioned event envelope.

Do not advertise end-to-end at-least-once delivery until a relay and its integration tests exist.

## Platform integration decision

See [CRM Outbox Platform Integration ADR](../architecture/outbox-platform-integration.md).

Numou Queue contains a mature lease/retry/dead-letter implementation, but it owns Queue's schema and audit model. CRM must not depend on Queue's application or PostgreSQL adapter, nor copy that implementation. A transport-neutral shared outbox contract in the platform layer is the intended integration point. Until it exists, CRM remains a producer-only outbox writer.

## Database support

V7 creates a general pending-row index on `(processed, created_at)`. V19 adds a tenant-leading partial index on `(tenant_id, created_at, id)` for unprocessed rows with a known tenant. The new index is intended for tenant-scoped pending scans and deterministic ordering.

The `tenant_id` column remains nullable and string-typed for compatibility with historical rows. Do not make it NOT NULL or rewrite legacy rows until an authoritative ownership reconciliation is complete. Do not drop the older index until the actual relay query plan and all consumers have been measured.

## Required relay contract

A future relay must:

1. Claim rows in bounded batches using a concurrency-safe PostgreSQL strategy (for example, row locking with `SKIP LOCKED` or an explicit lease state).
2. Scope every claim and completion mutation to a validated tenant envelope; never accept a tenant ID from an untrusted message field.
3. Avoid holding a database transaction open while making a network call. Persist a lease/claim, publish, then acknowledge in a separate short transaction.
4. Use a stable event ID as the broker idempotency key and document at-least-once semantics. Consumers must deduplicate.
5. Persist attempt count, next-attempt time, last error category, and terminal/dead-letter state. Apply bounded exponential backoff with jitter and an operational replay path.
6. Prevent two workers from concurrently owning the same row and recover expired leases after worker failure.
7. Preserve tenant identity in message headers/envelope and validate it again at the consumer boundary.
8. Expose pending age, pending count, publish success/failure, retry, lease-expiry, and dead-letter metrics without leaking payloads or personal data.
9. Keep payload serialization versioned and structured. Do not use Java `toString()` as a durable cross-version event schema; introduce a versioned envelope before a production relay is enabled.
10. Provide shutdown behavior, bounded concurrency, backpressure, and operational controls for pause/resume/replay.

## Required verification before enabling delivery

- PostgreSQL integration test proving aggregate mutation and outbox insert commit or roll back together.
- Two-tenant test proving a worker for tenant A cannot claim, publish, or acknowledge tenant B rows.
- Concurrent-worker test proving no duplicate claims while allowing expected duplicate broker delivery after crash/retry.
- Crash-window tests for failure before publish, after publish but before acknowledgement, and after lease expiry.
- Retry/dead-letter/replay tests, including poison payload behavior.
- Contract tests for event envelope versioning and consumer idempotency.
- Metrics and operational runbook review.

## Activation boundary

The current CRM module is a producer-side outbox writer only. A host may supply a relay, but it must satisfy this contract and share the verified tenant and transaction boundaries. Do not add an implicit CDI worker or broker dependency to the CRM adapter until the platform-level messaging/outbox capability and its ownership are confirmed.

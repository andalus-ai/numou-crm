# ADR: CRM Outbox Platform Integration

- Status: Accepted — adopt Numou Core Reliability as the shared delivery capability; CRM adapter and schema migration remain deferred pending contract/transaction compatibility tests.
- Date: 2026-12-16
- Scope: CRM event persistence and delivery ownership.

## Context

CRM currently writes to its own `crm_outbox` table through `CrmOutboxEventPublisher`. The writer derives tenant ownership from the verified `TenantScopeProvider`, but the table has no claim lease, fencing token, retry schedule, dead-letter state, acknowledgement operation, or broker adapter.

The initial review correctly rejected Queue's private outbox adapter as a CRM dependency, but missed the shared reliability implementation already present in the Numou Core repository (`andalus-ai/numu`).

## Verified platform capability

The Core repository contains `core/reliability`, split into four modules:

| Module | Responsibility |
|---|---|
| `numou-reliability-api` | Outbox/inbox models, retry and failure contracts |
| `numou-reliability-spi` | `OutboxStorePort`, `OutboxRelayPort`, idempotency and inbox ports |
| `numou-reliability-application` | `OutboxRelayService`, retry classification and relay orchestration |
| `numou-reliability-adapter` | PostgreSQL stores, JSON event serializer, Kafka publisher, scheduler, metrics and Flyway migrations |

Source inspection confirmed:

- `OutboxStorePort` supports append, bounded due-row claims, token-fenced updates, lookup and pending count.
- `OutboxClaim` carries a lease token and expiry.
- `OutboxRelayService` publishes an `EventEnvelope`, then records success or retry state through the claim-fenced store port.
- `OutboxEntry` carries attempt count, availability, publication state and bounded failure diagnostics.
- `EventEnvelope` carries `EventMetadata`, an envelope version and a `BusinessEvent` payload.
- `EventMetadata` includes event, correlation and causation identifiers, tenant, participant, actor, occurrence time and trace ID.
- The PostgreSQL adapter has migrations V100–V102 and PostgreSQL/Testcontainers integration tests, including lease/fencing coverage.

The reliability adapter is a Quarkus/PostgreSQL/Kafka implementation. CRM should depend inward on the API/SPI only where possible; it must not require the Kafka scheduler or adapter merely to persist its own event. A host deployment may compose the shared relay and transport adapter independently.

## Decision

1. **Adopt Numou Core Reliability as the canonical shared outbox/relay capability.** Do not extract another copy into CRM, and do not depend on Queue's queue-owned outbox.
2. CRM continues to own CRM domain events and the transaction that changes CRM aggregates. The shared reliability capability owns reusable delivery contracts and relay behavior.
3. Prefer an adapter boundary: CRM's producer maps CRM events into the shared `BusinessEvent`/`EventEnvelope` contract and appends through the shared outbox port in the same transaction as the aggregate mutation.
4. Do not introduce a direct dependency from CRM domain/application modules to Quarkus, Kafka, or the shared PostgreSQL implementation. Keep infrastructure composition in the adapter/host.
5. Do not assume the current CRM `DomainEvent` records already satisfy the shared `BusinessEvent` contract. Verify each event's stable event ID, event type, event version, tenant metadata, and aggregate identity before mapping. Do not generate a replacement event ID during mapping.
6. Keep the CRM-local `crm_outbox` producer as the compatibility path until a transactional integration test proves the shared store participates in the same reactive transaction and preserves tenant scope. Do not run two independent relays over the same event stream.
7. The shared reliability API and SPI are present in Numou Core, but CRM dependency resolution and reactor compatibility must be proven. CRM's parent currently declares `tech.kayys.numou:numou-framework:0.1.0-SNAPSHOT` via a relative path; align the dependency with the actual published Core artifact and parent/BOM rather than inventing a version or adding a local Quarkus override.
8. Queue remains a useful reference implementation for queue-specific operations, not a CRM dependency. Its outbox schema and audit lifecycle remain Queue-owned.

## Compatibility gaps to close before switching producers

| Concern | CRM today | Shared platform contract / required action |
|---|---|---|
| Event identity | Publisher creates a new random row ID; representative CRM event records already carry an event ID | Preserve the source event ID as the deduplication identity; test uniqueness and duplicate append behavior |
| Event type/version | CRM publishes `DomainEvent`; versioned `BusinessEvent` contract is required | Add explicit, stable event type and schema version; no class-name or `toString()` contract |
| Payload | Java `toString()` | Use the shared serializer and registered event types; test round-trip compatibility |
| Tenant | Verified tenant scope is written as nullable varchar | Map verified tenant UUID into envelope metadata; reject missing tenant for tenant-owned CRM events |
| Correlation/causation | Not represented in current CRM outbox schema | Propagate trusted execution metadata; do not fabricate correlation/causation |
| Aggregate identity | Current publisher uses generic `Crm` aggregate type | Map stable aggregate type and ID from the originating event/command contract |
| Transaction | Current local insert path exists | Prove shared append and CRM aggregate write are atomic under the actual reactive transaction manager |
| Delivery | Producer-only local table | Compose shared relay with fenced leases, retry, terminal failure/dead-letter handling, and transport adapter |
| Operations | No CRM relay proof | Verify pending age/count, attempt metrics, lease expiry, redrive authorization/audit and tenant-safe diagnostics |

Do not perform a one-shot replacement of CRM's outbox table. Use an additive, reversible migration only after compatibility and legacy reconciliation are complete. Historical rows must remain available for reconciliation; never invent tenant assignments for legacy rows.

## M3 implementation sequence

1. Confirm the published Maven coordinates and release lifecycle for Core Reliability API/SPI and the Core parent/BOM. Verify that CRM's actual parent resolves to the same platform version.
2. Inspect the complete Core contracts and adapter implementation at the selected immutable commit; record the compatible artifact version and API surface.
3. Add a CRM adapter mapping test from each CRM event type to a versioned shared business-event envelope. Assert stable event ID, tenant, event type/version, aggregate identity, occurred-at, correlation and causation.
4. Add an integration test proving CRM aggregate mutation and shared outbox append commit/rollback atomically under the real transaction boundary.
5. Add two-tenant isolation, duplicate event ID, lease expiry/fencing, retry, poison event, and publish/ack crash-window tests using PostgreSQL Testcontainers.
6. Only after those gates pass, switch the CRM producer behind a feature/configuration gate, preserve the legacy reader/reconciliation path, and deploy the shared relay exactly once per deployment topology.
7. Remove the legacy CRM outbox only in a later migration after all rows are drained/reconciled and rollback is no longer required.

## Consequences

- One platform-owned reliability implementation serves CRM, Finance, Support and other capabilities.
- CRM retains business-event and aggregate ownership without inheriting Queue's domain schema.
- At-least-once delivery is a platform relay property; consumers still require idempotency.
- CRM remains producer-only until shared append transactionality, event compatibility and deployment composition are demonstrated.
- This decision does not claim that CRM has already integrated with Core Reliability or that Quarkus 4 migration is complete.

## Verification performed

Inspected Numou Core's reliability API, SPI, application relay service, PostgreSQL adapter inventory, event envelope/metadata contracts, and migration/test inventory; inspected CRM's parent POM, adapter dependencies, and producer implementation; compared Queue's outbox ownership boundary. Repository source review only: no Maven build, PostgreSQL test, or end-to-end broker test was run for this ADR.

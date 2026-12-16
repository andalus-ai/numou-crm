# ADR: CRM Outbox Platform Integration

- Status: Accepted with security and compatibility gates — adopt Numou Core Reliability as the shared delivery capability; CRM adapter and schema migration remain deferred until tenant claim semantics, event compatibility, dependency resolution, and transaction tests pass.
- Date: 2026-12-16
- Scope: CRM event persistence and delivery ownership.

## Context

CRM currently writes to its own `crm_outbox` table through `CrmOutboxEventPublisher`. The writer derives tenant ownership from the verified `TenantScopeProvider`, but the table has no claim lease, fencing token, retry schedule, dead-letter state, acknowledgement operation, or broker adapter.

The initial review rejected Queue's private outbox adapter as a CRM dependency, but missed the shared reliability implementation in Numou Core (`andalus-ai/numu`).

## Verified platform capability and Maven coordinates

Core's `core/reliability` reactor contains:

| Module | Maven artifact |
|---|---|
| API | `tech.kayys.numou:numou-reliability-api:0.1.0-SNAPSHOT` |
| SPI | `tech.kayys.numou:numou-reliability-spi:0.1.0-SNAPSHOT` |
| Application | `tech.kayys.numou:numou-reliability-application:0.1.0-SNAPSHOT` |
| Adapter | `tech.kayys.numou:numou-reliability-adapter:0.1.0-SNAPSHOT` |

The artifact POMs inherit `tech.kayys.numou:numou-reliability:0.1.0-SNAPSHOT`; that aggregator inherits `tech.kayys.numou:numou-framework:0.1.0-SNAPSHOT`. CRM's root POM declares the same framework GAV through `../core/framework/pom.xml`, but the corresponding parent source/artifact resolution was not verified from the CRM checkout. These are source-declared coordinates, not proof that the artifacts are published or resolvable by CRM's build.

Source inspection confirmed the API/SPI, relay service, PostgreSQL adapter, versioned envelope and metadata, migrations V100–V102, and PostgreSQL/Testcontainers lease/fencing coverage.

## Critical tenant claim boundary

The current shared port exposes `nextDue(int limit)` without a tenant parameter. The PostgreSQL adapter's `CLAIM` query selects pending rows from `platform_outbox` globally and has no tenant predicate. Thus the current relay is a platform-wide worker, not a tenant-scoped worker.

This is not automatically a data leak: a separately authorized platform relay may intentionally process events for many tenants. But it is not equivalent to per-tenant claim isolation. Before CRM enables this relay, the deployment must explicitly choose and test one of these models:

1. **Privileged platform relay:** a narrowly authorized service identity may claim all tenants; it must preserve trusted tenant metadata in each envelope, route only to approved destinations, avoid exposing payloads in logs/metrics, and enforce tenant boundaries at every consumer.
2. **Tenant-scoped relay:** extend the shared port, implementation, and tests with tenant-scoped claims and tenant-scoped operational queries; no worker may claim another tenant's rows.

CRM must not imply tenant-scoped relay guarantees from its tenant-scoped producer. Do not enable the shared global relay in a tenant-isolated deployment until the platform owner explicitly selects and validates the operating model.

## Event contract compatibility

CRM events currently implement Foundation `DomainEvent`, not Core `BusinessEvent`. The shared `OutboxEntry` requires an `EventEnvelope<? extends BusinessEvent>`. CRM records such as `ReferralCreated` and `AccountRelationshipCreated` expose UUID `eventId`, `Instant occurredAt`, and stable `eventType()`, but do not yet provide `eventVersion()`.

Core `EventMetadata` uses a typed `EventId` and separate correlation/causation identifiers. Its convenience factory generates a new event ID, so it must not be used when wrapping an existing CRM event unless the generated ID is replaced with the source event ID through the supported typed constructor. The adapter must preserve the original CRM event ID and occurrence time; it must not silently generate a second identity.

A deliberate integration mapping is required:
- map each externally published CRM event to an explicit stable event type and `EventVersion`;
- construct metadata with the original event ID and verified tenant UUID;
- propagate correlation, causation, actor, participant and trace only when supplied by trusted execution context;
- retain aggregate type/ID explicitly where the consumer contract requires it;
- serialize through the shared versioned envelope serializer, never Java `toString()`.

Do not make every internal CRM domain event a public business event by default. Only events approved as ecosystem contracts should be adapted/published.

## Decision

1. **Adopt Numou Core Reliability as the canonical shared outbox/relay capability.** Do not extract another copy into CRM and do not depend on Queue's queue-owned outbox.
2. CRM continues to own CRM domain events and aggregate transactions. Core Reliability owns reusable delivery contracts and relay behavior.
3. Keep the mapping and append adapter in CRM infrastructure. CRM domain/application must not depend on Quarkus, Kafka, or the shared PostgreSQL implementation.
4. Do not switch producers until source identity, versioning, metadata propagation, tenant claim model, dependency resolution, and transaction atomicity are verified.
5. Keep the CRM-local `crm_outbox` as the compatibility path until those gates pass. Do not run two independent relays over the same event stream.
6. Queue remains a useful reference for queue-specific operations, not a CRM dependency.

## Compatibility gates

| Concern | Current state | Required action |
|---|---|---|
| Dependency | Core artifact POMs declare `0.1.0-SNAPSHOT`; publication/resolution not proven | Verify parent/BOM and reactor coordinates in an actual CRM build |
| Event interface | CRM events implement `DomainEvent`; Core requires `BusinessEvent` | Add explicit allowlisted event adapters and stable contract versions |
| Event identity | CRM events carry UUID event IDs; Core metadata uses typed `EventId` | Preserve source ID; test duplicate append/dedupe |
| Payload | CRM publisher currently stores Java `toString()` | Use versioned shared envelope serializer |
| Tenant | CRM producer derives verified tenant scope | Map UUID into envelope; reject missing tenant for tenant-owned events |
| Claim scope | Core `nextDue(limit)` and PostgreSQL claim are global | Explicitly authorize a privileged global worker or add tenant-scoped claim API |
| Correlation/causation | Not represented in current CRM outbox schema | Propagate trusted metadata only; do not fabricate |
| Aggregate identity | Current CRM publisher uses generic `Crm` aggregate type | Map stable aggregate type/ID where required |
| Transaction | Shared append uses the reactive persistence session; CRM transaction compatibility is unproven | Prove aggregate write + shared append commit/rollback atomically |
| Delivery | CRM currently has producer-only local persistence | Compose shared relay once, with retry/fencing and consumer idempotency |

Do not perform a one-shot replacement of CRM's outbox table. Use an additive, reversible migration only after compatibility and legacy reconciliation. Never invent tenant assignments for legacy rows.

## M3 implementation sequence

1. Verify Core parent/BOM and artifact resolution with the CRM Maven reactor; record immutable Core commit and resolved dependency tree.
2. Agree and document the global privileged-worker or tenant-scoped claim model with the platform owner.
3. Add adapter mapping tests for each approved CRM business event: stable ID, event type/version, tenant, occurred-at, aggregate identity and trusted metadata.
4. Prove shared append and CRM aggregate mutation commit/rollback atomically with the actual reactive transaction manager.
5. Add PostgreSQL tests for two-tenant isolation under the chosen claim model, duplicate identity, lease expiry/fencing, retries, poison events, and publish/ack crash windows.
6. Switch producer behind a configuration gate only after all gates pass; retain legacy read/reconciliation path.
7. Remove legacy CRM outbox only after all rows are drained/reconciled and rollback is no longer required.

## Consequences

- One platform-owned reliability implementation can serve CRM, Finance, Support and other capabilities.
- CRM retains business-event and aggregate ownership without inheriting Queue's schema.
- Delivery is at-least-once; consumers must remain idempotent.
- CRM remains producer-only until security, compatibility, transaction and deployment gates are demonstrated.
- This decision does not claim CRM has integrated Core Reliability or completed the Quarkus 4 migration.

## Verification performed

Inspected Core Reliability API/SPI/application/PostgreSQL adapter source, Maven module POMs, event envelope/metadata types, claim SQL and relay service; inspected CRM parent/adapter POMs, publisher and representative CRM events. This is source review only: no Maven build, PostgreSQL test or broker integration test was run.

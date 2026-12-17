# CRM Outbox Delivery Contract

Status: CRM producer persistence is implemented; Numou Core Reliability exists, but CRM has not yet been integrated with it and broker delivery is not verified for this repository.

## Current verified behavior

- `CrmOutboxEventPublisher` persists event rows to `crm_outbox`.
- Non-empty batches require the verified CRM `TenantScopeProvider`; tenant ownership is not accepted from event payloads.
- Atomicity with the aggregate mutation depends on the caller's reactive transaction/UnitOfWork and still requires an adapter integration test.
- CRM has no active relay, broker producer, retry scheduler, dead-letter handler, or delivery acknowledgement implementation.
- Representative CRM events expose stable `eventId` values, but the publisher creates a separate random persistence ID and serializes with Java `toString()`. This is not a durable, versioned event envelope.

Do not advertise end-to-end at-least-once delivery until the shared relay is composed with CRM and its integration tests pass.

## Platform integration decision

See [CRM Outbox Platform Integration ADR](../architecture/outbox-platform-integration.md).

Numou Core (`andalus-ai/numu`) contains `core/reliability`: API, SPI, application relay, and PostgreSQL/Kafka adapter. The source-declared artifacts are `tech.kayys.numou:numou-reliability-api:0.1.0-SNAPSHOT`, `numou-reliability-spi`, `numou-reliability-application`, and `numou-reliability-adapter`. Artifact publication and CRM dependency resolution have not been verified.

CRM events currently implement Foundation `DomainEvent`, while the shared `OutboxEntry` requires an `EventEnvelope` whose payload implements Core `BusinessEvent`. An allowlisted adapter must supply an explicit event contract version and preserve the original CRM event ID and occurrence time. Core's metadata convenience factory generates a new event ID; do not use it to wrap existing CRM events without preserving the source identity.

## Tenant claim and relay model

The current Core `OutboxStorePort.nextDue(limit)` and PostgreSQL claim query are global: they do not accept or apply a tenant predicate. The shared relay therefore behaves as a platform-wide worker, not a tenant-scoped worker.

Before enabling it, deployment must explicitly choose and validate one model:

- **Privileged platform relay:** a narrowly authorized platform identity may claim all tenants. It must preserve tenant metadata, route to approved destinations, avoid payload leakage in logs/metrics, and rely on tenant enforcement at consumer boundaries.
- **Tenant-scoped relay:** Core must add tenant-scoped claim and operational-query contracts and prove that one tenant worker cannot claim another tenant's rows.

A tenant-scoped producer does not, by itself, provide tenant-scoped delivery. Do not enable the global relay in a tenant-isolated deployment until the platform operating model is approved and tested.

## Database support

V7 creates a general pending-row index on `(processed, created_at)`. V19 adds a tenant-leading partial index on `(tenant_id, created_at, id)` for unprocessed rows with a known tenant. This is useful only if the chosen claim/query path filters by tenant; it does not make the current Core global claim tenant-scoped.

The CRM `tenant_id` remains nullable and string-typed for historical compatibility. Do not make it NOT NULL or rewrite legacy rows until authoritative ownership reconciliation is complete. Do not drop the older index until query plans and consumers are measured.

## Required integration contract

1. Preserve source event ID as shared envelope identity; never generate a replacement during mapping.
2. Publish only approved CRM events as `BusinessEvent` contracts with stable event type and explicit schema version.
3. Map tenant UUID from verified scope, occurrence time, aggregate type/ID, and trusted correlation/causation/actor/participant/trace metadata. Never fabricate missing metadata.
4. Append through the shared outbox port in the same transaction as the CRM aggregate mutation; prove commit and rollback with the real reactive transaction manager.
5. Choose the privileged-global or tenant-scoped relay model before activation.
6. Compose the shared relay/transport once per deployment topology; do not start duplicate workers against the same stream.
7. Use lease fencing, bounded claims, retry policy, terminal failure handling, shutdown behavior, bounded concurrency and backpressure.
8. Consumers must validate tenant metadata and deduplicate; delivery is at-least-once, not exactly-once.
9. Expose pending age/count, publish success/failure, retry, lease expiry and dead-letter metrics without logging payloads or personal data.
10. Keep payload serialization versioned and structured. Java `toString()` is not an event schema.

## Required verification before enabling delivery

- CRM reactor resolves the Core parent/BOM and Reliability artifacts at a single compatible version.
- Contract tests cover each approved event's stable ID, type/version, tenant, occurred-at, aggregate identity and trusted metadata.
- PostgreSQL integration test proves CRM aggregate mutation and shared outbox append commit/rollback atomically.
- Two-tenant tests prove the selected relay model: either privileged worker authorization and safe tenant routing, or tenant-scoped claims that cannot cross tenants.
- Duplicate event ID, concurrent worker, lease expiry/fencing, retry, poison event, and publish/ack crash-window tests pass.
- Consumer idempotency, metrics, deployment topology and operational runbook are reviewed.

## Activation boundary

CRM remains a producer-side local outbox writer until dependency, event-contract, tenant claim, transaction and runtime gates pass. Keep the legacy reader/reconciliation path during migration. Do not add a local CRM relay or implicit broker worker as a substitute for Core Reliability.

## Optional shared Reliability producer adapter (M4)

The adapter implementation is now available behind the build-time setting
`numou.crm.outbox.provider=reliability`. The existing CRM-local publisher remains
the default fallback when the setting is absent. The CRM adapter intentionally depends on the Reliability SPI, not the PostgreSQL/Kafka
implementation. A host that enables this provider must compose the compatible
`numou-reliability-adapter` (or another `OutboxStorePort` implementation) and
supply its required database migrations and configuration. Without that host
composition, the provider must remain disabled; CRM does not silently create a
local substitute or start a broker worker.

The shared adapter:

- derives tenant UUID from the verified `TenantScopeProvider` once per batch;
- maps only the explicitly allowlisted `ReferralCreated` and
  `AccountRelationshipCreated` events to versioned `BusinessEvent` contracts;
- preserves the source event UUID in `EventMetadata.eventId` and the original
  occurrence instant in both payload and metadata;
- rejects any CRM domain event that is not on the allowlist;
- appends through the platform `OutboxStorePort`, without starting a relay or
  introducing a CRM-owned broker integration.

The event contracts currently use version `1.0`. Correlation, causation, actor,
participant and trace metadata remain null because the current CRM publisher
contract does not provide trusted values for them; the adapter does not fabricate
these fields.

**Do not enable this setting in production yet.** The adapter and mapping tests
do not prove that the shared Reliability artifact is resolvable in every CRM
build, that the active reactive transaction is shared by CRM aggregate writes
and the Core outbox append, or that the chosen relay deployment is authorized.
Those remain explicit activation gates. The shared relay remains independently
disabled by default and must be configured using the platform's approved tenant
or privileged-global mode.

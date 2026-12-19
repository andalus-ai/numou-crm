# Shared Reliability Outbox Transaction Integrity

## Scope

The CRM adapter may publish approved CRM integration events through the platform-owned Numou Reliability outbox. The provider is opt-in and is not enabled in the production configuration by default.

## Transaction contract

The application UnitOfWork is implemented by CrmUnitOfWork, which delegates to Hibernate Reactive Panache withTransaction. CRM persistence adapters also use the same Panache reactive session. The shared PostgreSQL PgOutboxStore.append obtains that active session with Panache.getSession() and writes platform_outbox through it; it does not open an independent transaction.

The required invariant is:
- CRM aggregate persistence and shared outbox append commit together.
- If either operation fails, both writes roll back.
- Duplicate event IDs are idempotent at the platform outbox boundary.
- Tenant identity is sourced from the verified TenantScopeProvider and persisted in the shared envelope/outbox row.

## Integration test

SharedReliabilityOutboxTransactionTest runs the actual CRM publisher and the platform PgOutboxStore against PostgreSQL in the Quarkus test runtime. It verifies commit, forced rollback, duplicate event IDs, and tenant metadata.

The test profile enables numou.crm.outbox.provider=reliability; the production profile does not. The test runtime adds the platform Reliability adapter only in test scope. The test-only serializer registry explicitly registers CRM's versioned public contracts.

## Host composition requirements

A production host selecting the shared provider must:
1. Include numou-reliability-adapter (or an implementation of OutboxStorePort) and apply the platform Reliability migrations V100–V102.
2. Register crm.account.relationship.created and crm.referral.created with the shared event serializer registry.
3. Ensure CRM writes and OutboxStorePort.append use the same Hibernate Reactive session and transaction manager.
4. Configure the verified tenant context for HTTP, job, and message entry points.
5. Configure and authorize the platform relay independently; CRM does not start relay workers or publish directly to a broker.

A successful unit test or a host with a different persistence/transaction manager does not prove atomicity for that host. Each production composition must preserve the same-session contract and run an equivalent commit/rollback integration test.

## Activation gate

Do not enable the shared provider in production until the full CRM reactor and PostgreSQL integration test pass in CI, the selected host composition is verified, and tenant-scoped relay authorization is in place. The CRM-local outbox remains the default fallback until those gates are met.
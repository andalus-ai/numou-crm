# CRM Repository Agent Guidance

## Purpose

This repository owns CRM-specific customer relationships and revenue-development workflows: leads, opportunities, account relationships, referrals, territories, and CRM engagement capabilities. It is a capability module in the Numou ecosystem, not the canonical identity or customer-master system.

## Before changing code

1. Read this file and the relevant capability documentation under `docs/architecture/`.
2. Inspect the current implementation, tests, migrations, and dependency contracts. Do not assume documentation proves runtime behavior.
3. Check the current Numou parent/BOM and sibling repositories before adding dependencies or duplicating a capability.
4. Prefer extending existing domain/application/adapter boundaries over creating parallel modules.
5. Keep changes milestone-sized and coherent; avoid many tiny PRs.

## Domain ownership

- Ecosystem owns canonical Party, Person, Organization, and canonical identity/contact/address records.
- CRM owns CRM-specific associations and business processes: Lead, Opportunity, Pipeline, Account relationship, Referral, Territory, sales activity, and CRM-specific customer relationship metadata.
- Customer is a tenant-scoped business relationship/profile only where CRM-specific semantics are required. It must reference canonical Party identity rather than become a second identity master.
- Identity owns authentication principals and users. CRM may reference an actor/owner ID but must not duplicate identity lifecycle.
- Finance owns Money, credit/accounting balances, invoices, payments, and financial ledgers. Never represent monetary values as strings or floating-point numbers; reuse the approved Numou Money type.
- Workflow owns reusable workflow execution. Messaging owns delivery infrastructure. History owns cross-capability historical/audit records. CRM may publish domain events but must not reimplement these platforms.

## Architecture rules

- Preserve the domain -> application -> adapter dependency direction.
- Domain code must not depend on Quarkus, Jakarta REST, Hibernate, Panache, or persistence entities.
- Application use cases depend on domain ports and explicit context/authorization ports, not adapter implementations.
- REST resources are transport adapters; keep business rules in application/domain layers.
- Use typed IDs, value objects, explicit state transitions, and invariant-preserving methods.
- Avoid public mutable setters that bypass validation, lifecycle transitions, versioning, or event recording.
- Keep tenant context explicit at use-case/repository boundaries. Never trust tenant IDs from request bodies, query parameters, or unverified headers.
- All tenant-owned reads, writes, deletes, searches, counts, child records, and asynchronous work must be tenant-scoped.
- Cross-aggregate relationships must verify tenant ownership and use database constraints where practical.
- Use transactional outbox and idempotent consumers for reliable integration. Event envelopes must include tenant, event ID, schema version, occurred-at, and correlation/causation context as defined by shared contracts.
- Do not duplicate Party, Address, ContactPoint, Money, Workflow, Messaging, History, or other shared capabilities.
- Preserve backward compatibility for public APIs and database migrations. Never edit an already released migration; add a forward migration.
- Do not assign legacy records to a guessed/default tenant. Require verified ownership evidence and a reviewed reconciliation plan.

## Testing requirements

- Add domain tests for invariants and state transitions.
- Add application tests for use-case orchestration and failure paths.
- Add adapter/database integration tests for tenant isolation, persistence mapping, migrations, and outbox behavior.
- Include two-tenant tests for direct-ID access, search/list/count, update/delete, and cross-tenant relationships.
- Test nested/child data round-trips through persistence.
- Test idempotency and duplicate event delivery where events are involved.
- For shared Reliability outbox integration, run PostgreSQL-backed commit/rollback tests proving aggregate writes and `OutboxStorePort.append` share one reactive session; test duplicate event IDs and verified tenant metadata. Keep the shared provider disabled in production until the host composition passes the same gate.
- Run the affected Maven module tests and the repository reactor; report commands and actual results. Never claim tests passed unless they were executed.

## Dependency and version policy

- Inherit dependency versions from the approved Numou parent/BOM.
- Do not pin Quarkus or third-party versions in this repository unless the platform policy explicitly requires it.
- Coordinate Quarkus upgrades with the Numou parent/BOM and sibling modules; verify the complete reactor rather than upgrading one adapter in isolation.

## Documentation

- Keep the root README short and navigational.
- Put capability-specific architecture, contracts, operations, and runbooks under `docs/`.
- Update the capability matrix and tests when ownership or integration contracts change.
- Document deployment prerequisites and known limitations honestly; distinguish intended contracts from verified enforcement.

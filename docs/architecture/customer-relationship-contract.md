# Customer Relationship Contract

Status: target domain contract for incremental implementation. This document defines ownership and invariants; it does not claim that every rule is enforced by the current runtime.

## Purpose

CRM manages a tenant's commercial relationship with a canonical Ecosystem Party. It is not a second customer master and must not become the source of truth for a person's or organization's legal identity, contact points, or postal addresses.

The model must support both person and organization relationships, multiple products using CRM independently, and a Party participating in more than one tenant's CRM without leaking relationship data across tenants.

## Terms and ownership

| Concept | Owner | CRM responsibility |
|---|---|---|
| Party, Person, Organization | Ecosystem | Store a typed, explicit Party reference; resolve through an application port |
| ContactPoint, Address | Ecosystem | Store references and CRM-specific usage/role metadata only |
| CRM customer relationship | CRM | Own tenant-scoped relationship lifecycle, classification, ownership, segmentation references and relationship-specific attributes |
| Lead/prospect | CRM | Own qualification, source, assignment and conversion intent; a lead may exist before a canonical Party is linked |
| Account relationship | CRM | Own commercial relationship and hierarchy semantics; reference canonical Organization/Party |
| Authentication principal and actor | Identity | Store actor/principal references only |
| Money and financial records | Finance/Foundation shared contracts | Reuse shared Money; do not create CRM-local monetary primitives or ledgers |
| Activity delivery and durable cross-capability history | Messaging / History | CRM owns sales intent and activity references; shared capabilities own delivery and cross-capability history |

A CRM Customer is a relationship aggregate, not a replacement for Ecosystem Party. CRM-specific fields must be named and documented as relationship attributes rather than canonical profile fields.

## Identity association invariants

1. A persisted customer relationship references a canonical Party through an explicit, typed association.
2. A lead may remain unassociated while it is a prospect. Conversion must resolve or create the canonical Party through an approved Ecosystem application contract before creating the customer relationship.
3. CRM must not create or update canonical Party, Person, Organization, ContactPoint or Address records by writing directly to Ecosystem tables or persistence entities.
4. Email, phone, tax identifier, display name and address are matching evidence, not identity keys. Never silently merge or attach records based only on a matching value.
5. Identity resolution is an explicit, auditable operation. It must record the selected Party, the decision source, the actor/system identity, timestamp, and any confidence/review outcome supplied by the resolver.
6. A Party reference is tenant-scoped at the CRM relationship boundary. A valid Party identifier does not authorize access to another tenant's CRM relationship.
7. Do not assume global uniqueness for CRM customer numbers or Party-to-customer associations. Define uniqueness per business contract and migrate only after duplicate preflight and reconciliation.

The exact cardinality and uniqueness policy for multiple CRM relationships to the same Party within one tenant must be selected from actual product requirements before adding a restrictive database constraint. Do not encode an unreviewed assumption as a migration.

## Lifecycle and transaction boundaries

- Lead qualification, conversion, customer relationship activation, account linking and relationship closure are explicit use cases with invariant checks.
- State transitions must be expressed as domain operations. Public setters must not bypass validation, ownership checks, audit facts or event creation.
- Conversion must be idempotent. Repeating the same conversion command with the same idempotency key must return the original outcome, not create duplicate customers, accounts or Party associations.
- A local aggregate mutation and its outbox append must commit or roll back in the same database transaction. Do not publish to a broker inside the aggregate transaction.
- Cross-capability operations must use application ports and reliable messages/workflow orchestration. Do not attempt a distributed database transaction across Ecosystem, Identity, Finance or Workflow.
- Consumers must deduplicate by stable event identity and validate tenant metadata. At-least-once delivery is expected; exactly-once delivery must not be claimed.

## CRM-specific data versus canonical profile data

CRM may retain relationship-specific snapshots only when there is a defined business reason, such as a legally required quote snapshot or a time-bound interaction record. Such data must be labelled as a snapshot, include its effective/observed time and source, and must not be presented as the current canonical profile.

For ordinary customer profile screens, resolve canonical identity and contact/address data through Ecosystem-backed application ports or a projection with explicit source ownership and freshness semantics. Avoid keeping top-level email/phone/address fields and nested contact/address lists as competing mutable sources of truth.

Existing API fields and persisted legacy values must be handled through an additive compatibility plan. Do not delete columns, discard historical values, or backfill canonical Party data from unverified text fields in a one-step refactor.

## Monetary and scoring contracts

- Opportunity estimated, weighted and forecast values use the shared Numou Money abstraction, including currency. CRM must not use strings or binary floating-point values as monetary domain types.
- Weighted/forecast values are derived values, not independent authoritative balances. Define the probability basis, rounding policy and calculation timestamp/version; never silently mix currencies.
- Lead and opportunity scores are bounded, versioned business signals, not arbitrary unqualified doubles. A score contract must define scale, range, meaning, source/provider, model or ruleset version, and evaluated-at time.
- Optional AI scoring is supplied through an application port. The domain must remain usable without an AI provider, and missing/failed scoring must not block ordinary CRM workflows.
- Persist the score provenance needed to explain or reproduce a decision. Do not treat a score as an authorization decision or as a substitute for human review where policy requires it.

Changing existing numeric API or database types requires a compatibility review, data preflight, additive migration, and explicit rounding/null semantics. Reuse the existing shared Money and scoring contracts if already available; do not introduce parallel types.

## Tenant and data-access invariants

- Tenant identity comes only from verified host/security context or a validated asynchronous envelope.
- Every customer, lead, account, opportunity, relationship, activity and projection query must be scoped by tenant, including direct-ID reads, search, counts, exports, updates and deletes.
- Cross-aggregate references must be checked for tenant ownership in application logic and protected with database constraints where practical.
- A Party identifier or actor identifier is not a tenant identifier.
- Missing, ambiguous or unverified tenant context fails closed. No default tenant and no inferred ownership for legacy rows.
- CRM 360/read projections must preserve tenant scope and must not become an alternate source of truth for orders, invoices, shipments, support cases or identity.

## Activity and read-model boundaries

Sales activities are CRM-owned business facts, but high-volume activity history should not grow without bound inside Customer, Lead or Opportunity aggregates. Keep aggregate invariants and current summary state on the aggregate; use separately persisted activity records and paginated queries when volume, retention, audit or independent lifecycle requires it.

Customer 360 is a query composition/projection. Each field must identify its source capability and freshness behavior. Failure or lag in an optional source must not corrupt CRM write transactions.

## Migration sequence

1. Inventory current Customer fields, Party association records, APIs, persistence mappings and all consumers.
2. Classify each field as CRM relationship data, canonical Ecosystem data, or a deliberately retained historical snapshot.
3. Measure legacy nulls, malformed values, duplicates and missing Party references. Produce a read-only preflight report.
4. Agree the within-tenant Party association and customer-number uniqueness policy with consuming products.
5. Add or strengthen application-port contracts and tests without changing existing storage semantics.
6. Introduce additive schema/API compatibility changes. Backfill only from authoritative, reviewable mappings; quarantine unresolved rows.
7. Migrate reads/writes in a controlled compatibility window and verify both old and new paths.
8. Remove deprecated profile fields only after all consumers have migrated and reconciliation proves no required information is lost.

Every migration must be deterministic, rerunnable where feasible, observable, and accompanied by rollback/restore instructions. Never edit a released migration.

## Acceptance criteria for implementation

- Domain tests cover valid/invalid relationship transitions, lead conversion, idempotency and Party association invariants.
- Application tests prove that conversion calls Ecosystem through a port and rejects missing, ambiguous or cross-tenant association outcomes.
- Adapter tests prove canonical Party data is not written through CRM-owned tables and all CRM queries remain tenant-filtered.
- PostgreSQL tests cover two tenants, duplicate/retried conversion commands, uniqueness policy, foreign-key behavior and migration preflight.
- API compatibility tests cover legacy customer profile fields and the migration window.
- Money tests cover currency mismatch, precision, rounding and weighted-value calculation.
- Score tests cover range validation, provenance, version changes and provider absence/failure.
- Outbox tests prove aggregate state and event append commit/roll back atomically; consumer tests prove duplicate delivery is safe.
- Documentation distinguishes implemented enforcement from target contracts and records actual test/CI results.

## Non-goals

This contract does not move Party ownership into CRM, create a CRM-owned marketing automation engine, add loyalty/support/contract management, introduce a new event relay, or split the existing three Maven modules. Those capabilities belong to their existing or dedicated Numou bounded contexts.


## Association implementation note (M8)

The implemented persistence contract allows one Party to have multiple CRM Customer relationships, including within the same tenant, while each Customer has at most one Party association per tenant. Tenant/customer uniqueness is enforced in PostgreSQL; Party lookup is delegated to the Ecosystem `PartyLookupPort`. See [M8 implementation and deployment requirements](customer-party-association-m8.md), including the fail-closed behavior when a host has not installed an Ecosystem lookup provider.

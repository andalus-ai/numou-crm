# CRM Tenant Isolation: M1 Implementation Contract

Status: implementation contract; repository-level protections are present, but full deployment isolation is not yet proven by runtime integration tests.

## Goal

Make CRM data isolation explicit and consistent in standalone and embedded deployments. A tenant identifier supplied by request JSON, query parameters, or an unchecked header is never authoritative. Tenant scope must originate from the authenticated host runtime or a verified security integration.

## Deployment contract

### Standalone CRM

The standalone runtime must either install and configure the shared security integration that authenticates the caller and binds a verified tenant, or refuse to expose tenant-owned CRM operations until a trusted tenant resolver is configured. Missing, ambiguous, or unverified tenant context must fail closed. A ThreadLocal fallback or default tenant value is not authentication.

### Embedded CRM

The host must provide a trusted tenant-scope port backed by its authenticated request/job context. CRM must not infer tenancy from payload fields. Async work must carry an explicit, validated tenant envelope rather than rely on a request thread's context.

## Application boundary

The CRM application layer exposes a required tenant-scope port/value. The adapter implementation resolves scope only from the shared request context after its verified-tenant marker is set; it rejects missing, blank, and malformed tenant IDs. Non-HTTP callers need a separate adapter backed by a validated job/message tenant envelope.

Avoid relying only on ambient global state: it can leak between pooled threads, is hard to test, and does not naturally propagate to asynchronous work. If existing foundation context is used, always clear it in finally and test concurrent requests.

## Persistence rules

Tenant ownership applies to accounts, customers, leads, opportunities, referrals, territories, territory assignments, and CRM outbox rows. Lead and opportunity activity element collections inherit ownership through their tenant-scoped parent.

Repository adapters currently resolve tenant scope and include tenant predicates for aggregate reads, existence checks, list/search/count, update, and delete. Save paths stamp tenant ownership from the verified scope and validate relevant parent/relationship ownership. These source-level protections still require real database/runtime tests.

V15 adds composite tenant-aware foreign keys for account hierarchy, opportunity/customer, referral targets, territory hierarchy, and territory assignments. They are declared NOT VALID to preserve historical rows while enforcing new/updated writes. Existing NULL-owned legacy rows remain inaccessible to tenant-filtered repository operations until reconciled.

## Migration and legacy data

Do not assign all existing records to one invented default tenant. The migration process must remain staged:

1. Use the preflight/report to count records by table and identify records without a verified ownership mapping.
2. Establish the source of truth for tenant ownership. Existing participant_id or actor fields must not be treated as tenant IDs unless the domain contract explicitly confirms that equivalence.
3. Backfill only from a verified mapping, with an auditable mapping artifact and deterministic reruns.
4. Keep unresolved records quarantined or block tenant-required activation until reconciliation is complete.
5. Add non-null constraints and tenant-aware uniqueness only after the preflight is clean.
6. Provide rollback/restore instructions and verify the migration against a copy of representative legacy data.

Do not use IF NOT EXISTS as a substitute for validating an already-deployed schema.

## Uniqueness and relationships

Review current global indexes such as customer number uniqueness. Decide whether each key is globally unique or unique per tenant; where tenant-local, use a composite key/index (for example tenant_id plus customer_number) and account for existing duplicates during reconciliation.

All child rows must be reachable only through a parent in the same tenant. Where child tables lack their own stable ID, preserve existing persistence semantics while adding safe parent/tenant constraints rather than introducing unrelated API changes.

## Outbox boundary

The CRM adapter currently writes tenant-attributed outbox rows using the verified tenant scope. This repository does not contain a delivery relay or broker publisher. See [Outbox Delivery Contract](docs/operations/outbox-delivery-contract.md). Do not infer end-to-end delivery guarantees from successful outbox persistence.

## Acceptance tests

At minimum, integration tests must seed two tenants and verify:
- missing tenant context is rejected;
- tenant A cannot read tenant B records by direct ID;
- tenant A cannot update/delete tenant B records;
- list/search/count/pagination only return tenant A data;
- cross-tenant parent, child, and relationship IDs are rejected by both application checks and database constraints;
- uniqueness is enforced according to the documented tenant policy;
- activities and outbox processing cannot cross tenant boundaries;
- tenant context is cleared between reused worker threads;
- standalone and embedded compositions both provide verified scope;
- legacy migration preflight blocks unresolved ownership rather than silently assigning it.

Tests should exercise the real adapter/runtime and PostgreSQL behavior, not only mocked repositories.

## Current verified gaps

- Source inspection confirms tenant predicates and verified-scope resolution in the current repository adapters; this is not equivalent to proving the deployed security integration is active.
- V15 relationship constraints are NOT VALID pending historical reconciliation; the constraints' validation status and legacy violations need operational verification.
- Outbox producer persistence exists, but this repository has no relay/claim/ack/retry implementation or broker integration test.
- The CRM Maven reactor and real PostgreSQL two-tenant integration suite have not been demonstrated as passing in this workstream.
- The shared Quarkus 4 upgrade remains dependent on the shared Numou parent/BOM; CRM must not introduce a local Quarkus version override.

## Explicit non-goals

- Do not make CRM the canonical owner of party identity or contact verification; use Ecosystem references where their tenant contract is established.
- Do not trust request-provided tenant IDs.
- Do not claim production readiness until migration validation, integration tests, runtime security configuration, and asynchronous delivery ownership are verified.

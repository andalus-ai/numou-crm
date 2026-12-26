# M8 — Customer–Party Association Implementation

Status: implemented in the CRM repository; Ecosystem lookup remains a host-provided integration.
Date: 2026-12-26

## Ownership and cardinality

- Ecosystem remains the sole owner of canonical Party identity and lifecycle.
- CRM owns the commercial/customer relationship and the association record.
- One CRM Customer may have at most one Party association in its tenant.
- One Party may have multiple CRM Customer relationships, including multiple relationships in the same tenant. A global or tenant-local unique constraint on `party_id` is intentionally absent.
- Tenant scope is resolved from the verified runtime context. It is never accepted from a command, URL, or request body.
- The association table has a composite foreign key to `crm_customers(id, tenant_id)`; it does not create a CRM-owned foreign key to Ecosystem's Party table.

## Implemented

1. Added `CustomerPartyAssociationEntity` and a tenant-scoped repository adapter.
2. Added migration V20 with tenant/customer uniqueness, non-unique tenant/Party lookup index, and composite customer ownership FK.
3. Changed `findByPartyId` to return a collection to reflect the actual many-relationships-to-one-Party cardinality.
4. Wired `AssociateCustomerWithPartyHandler` into `CrmService`, its implementation and the CDI composition root.
5. Added `PUT /api/v1/customers/{customerId}/party` with a Party UUID request body.
6. Same-customer/same-Party replay returns the existing association. A different Party for an already-associated customer is rejected. A database uniqueness constraint is the concurrency authority; an identical concurrent insert is re-read and treated as idempotent.
7. Added PostgreSQL-backed adapter tests for same-tenant multiplicity, cross-tenant isolation and reassociation rejection.

## Ecosystem lookup integration

The application consumes the canonical `PartyLookupPort` contract from `numou-ecosystem-application`. CRM deliberately does not query Ecosystem tables directly and does not add the Ecosystem JDBC persistence module as a dependency: that module carries its own Flyway migrations, which would collide with CRM's independently versioned `db/migration` namespace on a shared datasource.

A fail-closed `@DefaultBean` is supplied so CRM can start when no Ecosystem adapter is installed. It rejects lookup requests with a configuration error. A deployment that enables this endpoint must install a host-provided `PartyLookupPort` bean backed by the supported Ecosystem integration. Until that provider is installed, the association endpoint returns 503 and no association is written.

This is an explicit integration boundary, not a successful live Party lookup. Do not describe the feature as fully operational in a deployment until the provider and its contract tests are present.

## Validation limits

- Source and migration changes are committed in this milestone.
- PostgreSQL-backed tests are included but have not been executed in this environment.
- CI must confirm Maven compilation, Flyway migration validation and the PostgreSQL tenant tests.
- No existing customer records are backfilled or matched to Parties. Matching remains an explicit operation; CRM does not infer identity from email, phone, name or tax ID.

# Customer and Ecosystem ownership

## Decision

Ecosystem is the system of record for canonical party identity and reusable party data. CRM owns the commercial relationship with that party.

| Concern | Owner | CRM responsibility |
|---|---|---|
| Party identity and party type | Ecosystem | Reference by `PartyId`; do not create a second canonical identity |
| Person and organization profiles | Ecosystem | Read through an application port; retain only CRM-specific snapshots when explicitly required |
| Contact points and postal addresses | Ecosystem | Associate and select them for a CRM relationship; do not silently fork canonical records |
| Customer number, lifecycle, segment, owner, source, relationship status | CRM | Own and validate |
| Leads, opportunities, pipeline, sales activities, referrals, territories | CRM | Own and publish domain events |
| Credit exposure, balances, payment terms | Finance | CRM may display projections; it must not become the financial ledger |

## Current-state observations

- `CustomerPartyAssociation` already expresses a tenant-owned CRM Customer role linked to an Ecosystem `PartyId`.
- `Customer` still stores profile-like fields and embedded contact/address collections. These are legacy compatibility fields, not a second canonical identity model.
- `EcosystemParticipantAdapter` is build-property gated because the Ecosystem repository port has no active CDI provider in the current composition. Do not enable the adapter until a provider is supplied and integration tests prove its behavior.
- The current domain model contains no evidence that a full Party/ContactPoint/Address migration can safely be performed in one step.

## Migration sequence

1. **Read compatibility:** resolve the associated Party through an application-level port. Missing Party records must produce an explicit not-found/inconsistent-association result, not an empty fabricated profile.
2. **Association integrity:** enforce tenant-scoped uniqueness for the CRM customer-to-party relationship and ensure all lookups execute under verified tenant context.
3. **Write ownership:** new canonical profile/contact/address writes go to Ecosystem. CRM commands may reference Ecosystem identifiers and retain CRM-specific role metadata.
4. **Legacy bridge:** preserve existing customer profile and nested contact/address columns while old records are reconciled. Mark legacy fields as deprecated in API and persistence documentation; do not drop them in this milestone.
5. **Read model:** build a CRM Customer 360 projection from CRM relationship data plus Ecosystem party/contact/address data. The projection is explicitly a read model, not an alternate master.
6. **Retirement:** only after reconciliation reports zero unresolved rows, API consumers have migrated, and rollback has been tested may a later migration remove duplicated columns.

## Required invariants

- A CRM customer is a tenant-owned relationship role; an Ecosystem Party is a canonical identity.
- A Party may be related to multiple CRM roles only where the business rules permit it; uniqueness must be scoped to the intended relationship type and tenant.
- No client-supplied tenant identifier is trusted for association or lookup.
- Cross-context references are identifiers, not ORM relationships across bounded contexts.
- No destructive backfill or column drop without an evidence-backed preflight and reversible rollout.
- Customer profile reads must make the source and freshness of projected data observable.

## Acceptance tests

- A customer can be associated with an existing Party and read it back.
- A customer cannot associate with a Party from another tenant.
- A missing or inactive Party is handled explicitly.
- Duplicate association attempts are idempotent or rejected by a documented constraint.
- CRM relationship updates do not mutate Ecosystem master data.
- Ecosystem profile changes update the Customer 360 projection without duplicating canonical data.
- Legacy customers without a Party association remain readable during the compatibility window.
- Reconciliation is repeatable and reports unresolved records without destructive side effects.

## Out of scope

This milestone does not replace the customer aggregate wholesale, delete legacy fields, or invent an Ecosystem persistence adapter. Those changes require verified Ecosystem ports, migration evidence, and consumer compatibility.

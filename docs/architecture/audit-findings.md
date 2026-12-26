# CRM Baseline Audit Findings

Audit baseline: repository default branch `main`, inspected 2026-12-16. Findings are based on source files and migrations inspected for M0; runtime behavior and full CI were not executed in this audit.

## Confirmed observations

### 1. Root documentation is incomplete

- Root `README.md` contains only a placeholder title.
- No root `AGENTS.md` existed at the inspected revision.

Action: add repository guidance and navigational architecture docs.

### 2. Customer model mixes CRM relationship data and canonical profile data

The Customer aggregate and persistence entity contain names, email, phone, address, company and tax data, while the code also introduces `CustomerPartyAssociation` and an Ecosystem Party lookup port.

Action: clarify CRM Customer as a tenant-scoped relationship and migrate canonical identity/contact/address ownership toward Ecosystem through explicit association. Do not delete legacy fields until API and data compatibility are understood.

### 3. Nested contact/address persistence mapping is incomplete

The Customer entity declares `contacts` and `addresses` element collections. The inspected `CustomerMapper` maps scalar fields but does not map those collections in either `toEntity` or `toDomain`. The creation handler populates nested values, so this is a concrete round-trip data-loss risk.

Action: add mapper round-trip tests and decide whether these records should be CRM-owned contact-role/address snapshots or references to Ecosystem ContactPoint/Address. Prefer Ecosystem ownership for canonical values.

### 4. Monetary and scoring types need stronger contracts

- Customer `creditLimit` is represented as a String.
- Opportunity estimated/weighted values use primitive doubles.
- Lead score uses a primitive double with no visible bounded scoring value object in the inspected aggregate.

Action: use the shared Numou Money abstraction for monetary values and define a bounded, versionable scoring contract. Review persistence/API compatibility before changing types.

### 5. Customer aggregate has overlapping profile representations

The aggregate stores top-level address/contact fields and also nested address/contact lists. This creates unclear source-of-truth and primary/billing/shipping semantics.

Action: define canonical source ownership and remove duplication through staged compatibility migrations, not an immediate destructive refactor.

### 6. Tenant isolation has substantial existing work but needs verification

The repository includes a tenant-scope provider that requires a verified request context, tenant-scoped customer repository queries, tenant ownership migrations, a preflight script, and a detailed M1 contract. The contract itself explicitly states that it is not proof of deployed enforcement.

Action: inspect every repository operation, child-table ownership, outbox processing, standalone security wiring, embedded host integration, and database constraints. Run real two-tenant adapter tests before making a production-readiness claim.

### 7. Existing uniqueness policy is unresolved

The initial customer migration creates a globally unique index on `customer_number`; the later tenant migration explicitly defers changing it until legacy duplicates and ownership are reconciled.

Action: document whether customer numbers are globally unique or tenant-local. If tenant-local, perform a duplicate/preflight report and add a safe composite uniqueness migration only after reconciliation.

### 8. Activity collection lifecycle needs review

Lead and Opportunity activities are embedded as element collections. This may be acceptable at small scale, but it couples activity growth and writes to aggregate persistence and does not provide a clearly independent activity lifecycle.

Action: measure expected volume and retention; consider dedicated activity records and query projections if growth, audit, or pagination requires it.

### 9. Build and Quarkus compatibility are not yet verified

The CRM adapter inherits Quarkus/plugin versions from the Numou parent/BOM. This repository should not independently pin versions. No Maven build was run during this source audit.

Action: verify the parent/BOM's approved Quarkus 4.x alignment and run the full CRM reactor plus relevant sibling compatibility tests.

## M0 exit criteria

- [x] Repository structure and three-module Maven boundary identified.
- [x] Existing CRM capabilities inventoried at source level.
- [x] Domain ownership and target capability matrix documented.
- [x] Initial source-level risks recorded.
- [ ] Full tenant repository and async-path audit completed.
- [ ] Persistence round-trip and migration tests executed.
- [ ] Parent/BOM and Quarkus 4.x build compatibility verified.
- [ ] CI evidence recorded.

Do not mark M0 fully complete until the remaining evidence items are satisfied.


## M7 follow-up audit (2026-12-26)

The M0 baseline above is historical. The focused [M7 Customer Domain and Party Association Source Audit](customer-domain-audit-m7.md) inspected the current source tree and confirmed that the Party association port/handler are not wired through an adapter and CRM composition root, and that lead conversion lacks a visible atomic/idempotent orchestration contract. Consult M7 before implementing customer identity or conversion changes. No runtime tests were run for M7.


## M8 follow-up (2026-12-26)

M8 implements the Customer–Party persistence and composition path with tenant-scoped constraints and explicit many-customers-to-one-Party cardinality. The Ecosystem lookup contract is consumed through `PartyLookupPort`; absent a host implementation, a fail-closed default returns a configuration error. PostgreSQL-backed tests were added but not executed locally. See [M8 implementation record](customer-party-association-m8.md).

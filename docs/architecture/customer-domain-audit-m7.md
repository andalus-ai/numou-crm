# M7 — Customer Domain and Party Association Source Audit

Audit date: 2026-12-26
Scope: current `main` source tree, focused on Customer, CustomerPartyAssociation, lead conversion, persistence mapping, tenant ownership, and adapter composition.

This is a source-level audit. It does not claim runtime enforcement or test success. No code, API, schema, or migration changes are made by this milestone.

## Executive result

The repository has the beginnings of the intended relationship boundary, but the Party association path is not operationally complete. The domain record, repository port, command, and handler exist; the adapter repository implementation and composition path are absent from the inspected adapter tree and handler composition root.

The existing Customer aggregate remains a mixed legacy profile/relationship object. Lead conversion currently creates a new Customer and marks the Lead converted using two repository saves, without a visible shared UnitOfWork, idempotency key, or canonical Party association.

Do not treat the presence of `CustomerPartyAssociation` or its handler as proof that customer identity is integrated with Ecosystem.

## Confirmed findings

### M7-01 — Party association is not end-to-end wired (P0)

Evidence:
- Domain defines `CustomerPartyAssociation` and `CustomerPartyAssociationRepository`.
- Application defines `AssociateCustomerWithPartyCommand` and `AssociateCustomerWithPartyHandler`.
- The inspected CRM adapter source tree contains no `CustomerPartyAssociation` persistence entity or repository implementation.
- `CrmHandlerProducers` does not construct or expose `AssociateCustomerWithPartyHandler`; `CrmService` and the inspected REST resource do not expose this use case.
- The Ecosystem lookup port is injected into the handler, but no verified complete host composition for this use case was found.

Impact: the association path cannot be considered a usable application capability in the current composition.

Required next implementation:
1. Confirm the canonical Party ID representation and Ecosystem lookup contract from the actual shared artifact.
2. Agree association cardinality and whether a Party may have multiple customer relationships within one tenant.
3. Add tenant-scoped persistence and additive migration; do not infer ownership for legacy customer rows.
4. Wire the use case through the CRM service/API composition only after adapter integration tests exist.
5. Prove two-tenant isolation, duplicate/retry behavior, and cross-tenant association rejection.

Do not add a global unique constraint on `party_id` or assume one Party can only have one CRM relationship. A tenant-local uniqueness policy requires product confirmation and duplicate preflight.

### M7-02 — Lead conversion is not atomic or idempotent (P0)

Evidence:
- `ConvertLeadHandler` loads a lead, constructs a new Customer, changes lead status to CONVERTED, saves the customer, then saves the lead.
- The handler does not accept or persist an idempotency key.
- The handler does not use the injected shared `UnitOfWork` pattern used by several referral/territory handlers.
- The flow does not resolve or associate a canonical Ecosystem Party.
- The generated customer number is derived from the new customer UUID, while the database also has a legacy global unique index on `customer_number`.

Impact: a failure between the two saves can leave an orphan customer or a lead that can be retried into duplicate customer creation. A status check alone does not provide retry-safe conversion.

Required next implementation:
1. Define conversion command idempotency and a durable conversion outcome/unique key.
2. Resolve or create canonical Party through an explicit Ecosystem application port before customer activation.
3. Save the CRM customer, association and lead transition in one CRM database transaction/UnitOfWork, with a same-transaction outbox append for published events.
4. Make retries return the original customer outcome.
5. Test failures before and after each persistence operation, duplicate commands, concurrent requests and tenant boundaries.

Do not attempt a distributed transaction with Ecosystem. Use an explicit workflow/saga contract if canonical Party creation is a remote operation.

### M7-03 — Customer still mixes canonical profile fields with CRM relationship data (P1)

Evidence:
- `Customer` contains first/last/company names, email, phone, tax ID, website and top-level address fields.
- It also contains nested `CustomerContact` and `CustomerAddress` collections.
- `CustomerEntity` persists the same scalar profile fields and nested collections.
- `CreateCustomerHandler` and `UpdateCustomerHandler` populate these fields directly.

Impact: there are competing representations of canonical identity/contact/address data and unclear rules for which representation is authoritative.

Required next implementation:
- Preserve legacy API and storage during transition.
- Classify each field as CRM relationship metadata, canonical Ecosystem data, or an explicitly labelled historical snapshot.
- Replace mutable canonical fields with references/projections through application ports in a staged compatibility migration.
- Keep CRM-specific contact roles/relationship metadata only when they are distinct from canonical ContactPoint ownership.

### M7-04 — Aggregate mutation API bypasses domain invariants (P1)

Evidence:
- `Customer` exposes setters for most fields, including `setActive`, `setCustomerNumber`, `setCompanyName`, `setCurrencyCode`, `setContacts` and `setAddresses`.
- Several setters update timestamps/version, while others do not, so mutation semantics are inconsistent.
- Nested `CustomerContact` has a public `setPrimary` despite being a value object; collection exposure is unmodifiable but contained objects remain mutable.
- Address type is a free-form String; the constructor derives billing/shipping flags from string equality.
- `removeContact` and `removeAddress` increment version even if no item was removed.

Impact: invalid states and inconsistent version/audit behavior can be introduced outside explicit domain operations.

Required next implementation:
- Replace public mutation with invariant-preserving operations and explicit lifecycle methods.
- Make value objects immutable; primary selection should replace/rebuild the value object or be modelled as relationship state.
- Use typed contact/address role values with explicit legacy parsing.
- Define no-op semantics and version increments consistently.
- Preserve mapper reconstruction support without public domain setters (e.g. dedicated reconstitution/factory strategy).

### M7-05 — Customer repository save semantics need a focused correction (P1)

Evidence:
- `CustomerRepositoryImpl.save` looks up an existing row by customer ID and verified tenant.
- If no tenant-owned row is found, it attempts to persist the incoming ID as a new row. A foreign-tenant ID is not overwritten because the primary key is global, but the result is an opaque database conflict rather than an explicit ownership failure.
- The update copy method replaces nested collections but does not copy the incoming aggregate version, and the persistence/version strategy needs to be verified against the inherited BaseEntity optimistic-lock behavior.
- The adapter sets the tenant on every mapped object; this is correct as a trust boundary but must not be interpreted as permission to reassign an existing record.

Required next implementation:
- Distinguish create from update explicitly in the repository/application contract.
- For update, require a tenant-owned row and fail with a non-disclosing not-found/ownership result when absent.
- For create, reject pre-existing IDs deterministically and use database uniqueness as the final concurrency guard.
- Verify optimistic locking and aggregate version behavior against the shared BaseEntity.
- Add two-tenant tests for foreign-ID save/update/delete attempts.

### M7-06 — Legacy uniqueness and child ownership remain migration concerns (P1)

Evidence:
- V3 creates a globally unique index on `customer_number`.
- V8 deliberately leaves `tenant_id` nullable for reconciliation and explicitly defers changing customer-number uniqueness.
- V3 child collection tables have `customer_id` columns but no declared foreign key in that migration.
- No verified tenant ownership reconciliation was performed as part of this source-only audit.

Required next implementation:
- Measure global and tenant-local duplicates before deciding uniqueness semantics.
- Verify actual deployed constraints and Flyway migration state.
- Add child foreign keys and tenant-safe constraints only after checking existing data and delete semantics.
- Keep unreconciled legacy records inaccessible through tenant-scoped operations; never assign a default tenant.

## Recommended implementation sequence

| Order | Work | Exit evidence |
|---|---|---|
| M8 | Complete Party association adapter and composition | PostgreSQL tests, verified Ecosystem contract, two-tenant tests, cardinality decision |
| M9 | Make lead conversion transactional and idempotent | rollback/retry/concurrency tests; stable conversion outcome |
| M10 | Separate CRM relationship fields from canonical profile data | compatibility matrix, preflight report, additive migration and API tests |
| M11 | Harden Customer aggregate mutation and repository create/update semantics | domain invariant tests, optimistic-lock tests, foreign-ID tenant tests |
| M12 | Resolve customer-number and child-table constraints | duplicate report, migration verification and safe forward migration |

## Explicit non-goals

- No immediate deletion of legacy customer profile columns.
- No inferred Party matching from email, phone, name or tax ID.
- No unreviewed global or tenant-local uniqueness constraint on Party association.
- No new CRM Maven module.
- No CRM-owned Party, ContactPoint, Address, Money, identity, messaging, workflow, or outbox relay implementation.
- No claim of successful Maven or PostgreSQL tests; this milestone inspected source only.

## Validation performed

- Inspected Customer aggregate, Party association model/port, create/update/associate handlers and lead conversion handler.
- Inspected Customer persistence entity, mapper, repository adapter, tenant ownership migration and initial customer schema.
- Inspected CRM handler composition root and adapter recursive source tree.
- Confirmed the inspected adapter tree has no CustomerPartyAssociation persistence entity/repository implementation.
- No Maven build or test suite was executed.


## M8 implementation follow-up

M8 has added the missing tenant-scoped association entity/repository, migration V20, service/API composition, and PostgreSQL-backed tenant/cardinality tests. The association cardinality is now explicit: one Party may relate to multiple CRM customers in one tenant; one customer may have only one Party link in its tenant. The live Ecosystem lookup provider remains a host integration requirement and defaults to fail-closed behavior. See [M8 implementation record](customer-party-association-m8.md). The tests are included but their execution remains pending CI; M8 does not claim runtime validation.

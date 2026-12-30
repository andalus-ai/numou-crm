# Numou CRM Architecture

## Mission

Numou CRM manages tenant-scoped business relationships and revenue-development processes across Numou products. It is reusable by standalone CRM applications and by products such as commerce, F&B, logistics, workforce, and ERP.

CRM is not the canonical identity, customer master, finance ledger, messaging platform, or workflow engine.

## Existing repository shape

The current Maven reactor contains three modules:

- `numou-crm-domain`: CRM domain model, identifiers, value objects, events, and repository ports.
- `numou-crm-application`: commands, queries, handlers, application ports, and orchestration.
- `numou-crm-adapter`: REST, persistence, tenant-context integration, and event publishing.

Keep these as the initial packaging boundaries. Introduce finer capability boundaries only when they create independent ownership, lifecycle, dependency, or deployment value.

## Capability boundaries

| Capability | CRM owns | Shared capability / integration |
|---|---|---|
| Customer relationship | Tenant-scoped CRM relationship, CRM status and segmentation references | Ecosystem owns canonical Party, Person, Organization, ContactPoint and Address |
| Lead | Prospect qualification, source, status, assignment and conversion | Identity supplies actor references; Messaging handles delivery |
| Account | CRM account relationships, hierarchy and ownership | Ecosystem supplies organization identity |
| Opportunity | Deal lifecycle, pipeline stage, forecast inputs and close outcome | Finance owns Money and actual financial records |
| Referral | Referral lifecycle, referrer and conversion relationship | Workflow may orchestrate cross-capability processes |
| Territory | Sales territory hierarchy and assignments | Identity supplies users/teams where applicable |
| Engagement | CRM activity and interaction references relevant to sales | Messaging owns channels/delivery; History owns durable cross-capability history |
| Campaign | CRM-specific campaign intent only if no dedicated Marketing capability owns it | Prefer a dedicated Marketing capability for audience, consent, journeys and campaign execution |
| Customer 360 | CRM query/read composition and CRM-specific projections | Source systems remain authoritative for orders, invoices, shipments, support cases and identity |

## Customer identity rule

A CRM Customer must not become a second canonical Person or Organization. Use an explicit, tenant-scoped association to an Ecosystem Party. CRM may retain CRM-specific relationship fields, but canonical identity and contact/address lifecycle belong to Ecosystem.

Do not silently merge or infer Party identity based only on email, phone, tax ID, or display name. Identity resolution must be an explicit, auditable workflow with confidence and review rules.

## Tenant and security contract

Tenant scope must come from authenticated host/runtime context or a validated asynchronous message envelope. Payload fields and unverified headers are never authoritative. Missing or ambiguous scope fails closed.

Apply tenant scope to all tenant-owned aggregates and children, including customer, account, lead, opportunity, referral, territory, assignments, activities, outbox records, and projections. Enforce relationship consistency in application logic and, where practical, composite database constraints.

Legacy rows without verified ownership remain quarantined. Never invent a default tenant.

See [Tenant isolation contract](../tenant-isolation-m1-contract.md) and [operations preflight](../../db/preflight/README.md).

## Integration rules

- Use explicit application ports for Ecosystem, Identity, Finance, Workflow, Messaging, History, and other capabilities.
- Avoid direct dependencies on another capability's persistence entities or tables.
- Publish integration events through the transactional outbox.
- Event consumers must be idempotent and tenant-aware.
- Prefer query/read models for cross-capability 360° views; do not copy source-of-truth records into CRM.
- Keep external API contracts versioned and backward compatible.

## Persistence and domain rules

- Use typed identifiers and domain value objects.
- Keep monetary amounts in the shared Numou Money abstraction; never use `String` or `double` for money.
- Use `BigDecimal` only at boundaries that must interoperate with a defined decimal contract, then map to the shared Money type.
- Persist aggregate-owned collections consistently and test full round-trip mapping.
- Avoid unbounded activity collections inside frequently updated aggregates; consider separately persisted activity records/read models when growth warrants it.
- State changes must go through invariant-preserving domain methods.

## Packaging and optionality

The three current Maven modules remain the stable packaging baseline. CRM capabilities should be optional at composition/runtime level where practical. Do not split every folder into a Maven module or repository prematurely. A future split must demonstrate independent release/deployment needs, a stable API/event contract, and no duplicated domain ownership.

## Delivery expectations

Each milestone should include:
- scope and non-goals;
- migration/API/event compatibility notes;
- domain and adapter tests;
- tenant-isolation evidence;
- dependency and Quarkus compatibility evidence;
- operational documentation;
- one coherent PR with actual CI results.


## Customer domain audit

- [M7 Customer Domain and Party Association Source Audit](customer-domain-audit-m7.md) records the verified source-level gaps in Party association wiring, lead conversion atomicity/idempotency, Customer aggregate mutation, and repository ownership semantics. It separates findings from runtime proof and defines the next implementation sequence.


## Customer–Party association

- [M8 implementation record](customer-party-association-m8.md) documents the tenant-safe persistence model, explicit cardinality, service/API wiring, and the fail-closed host integration requirement for Ecosystem Party lookup.


## Lead conversion reliability

- [M9 atomic and idempotent lead conversion](atomic-lead-conversion-m9.md) defines the tenant-scoped conversion ledger, transaction boundary, idempotency behavior, and explicit Party association boundary.

# Numou CRM

Numou CRM is the CRM bounded context for tenant-scoped customer relationships, leads, accounts, opportunities, referrals, territories, and sales engagement.

## Architecture

- [Architecture and domain boundaries](docs/architecture/README.md)
- [Customer relationship contract](docs/architecture/customer-relationship-contract.md)
- [M8 Customer–Party association implementation](docs/architecture/customer-party-association-m8.md)
- [M9 atomic lead conversion](docs/architecture/atomic-lead-conversion-m9.md)
- [M7 customer domain audit](docs/architecture/customer-domain-audit-m7.md)
- [Capability ownership matrix](docs/architecture/capability-matrix.md)
- [Baseline audit findings](docs/architecture/audit-findings.md)
- [Tenant isolation contract](docs/tenant-isolation-m1-contract.md)
- [Tenant isolation preflight](db/preflight/README.md)
- [Outbox delivery contract](docs/operations/outbox-delivery-contract.md)
- [Outbox platform integration decision](docs/architecture/outbox-platform-integration.md)
- [Agent engineering guidance](AGENTS.md)

## Maven modules

- `numou-crm-domain`
- `numou-crm-application`
- `numou-crm-adapter`

## Domain ownership

CRM owns CRM-specific relationship and sales processes. Ecosystem remains the canonical owner of Party, Person, Organization, ContactPoint and Address. Finance owns Money and financial records; Identity owns authentication principals; Workflow, Messaging, History and Document remain shared capabilities.

A CRM Customer is a tenant-scoped commercial relationship associated with a canonical Ecosystem Party, not a second customer identity master. Leads may exist before Party association; conversion must resolve identity explicitly and idempotently. See the customer relationship contract for invariants and migration guidance.

## Development

Use the approved Numou parent/BOM for dependency and Quarkus versions. Run the affected module tests and the complete CRM Maven reactor before proposing changes. Tenant isolation must be verified with real adapter/database tests; documentation alone is not evidence of enforcement.

This repository is evolving incrementally. See the audit findings and milestone PRs for verified implementation status and known gaps.

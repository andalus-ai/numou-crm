# CRM Capability Matrix

This matrix defines intended ownership. It is not a claim that every capability is implemented or production-ready.

| Capability | Current CRM evidence | Target ownership | Priority |
|---|---|---|---|
| Customer relationship | Customer aggregate, Party association, contacts/addresses | CRM relationship references Ecosystem Party; no duplicate canonical profile; governed by the [customer relationship contract](customer-relationship-contract.md) | P0 |
| Lead management | Lead aggregate, status, assignment, conversion | CRM | P1 |
| Account management | Account aggregate and relationships | CRM relationships over Ecosystem Organization | P1 |
| Opportunity/pipeline | Opportunity aggregate, stage, pipeline queries | CRM; shared Money for values | P1 |
| Territory | Territory and assignment aggregates | CRM | P2 |
| Referral | Referral lifecycle and handlers | CRM | P2 |
| Activities | Lead/opportunity activity value objects and customer contact operations | CRM activity capability with bounded persistence | P2 |
| Marketing | Email template/campaign types exist | Reassess ownership against dedicated Marketing capability; avoid campaign engine duplication | P3 |
| Customer 360 | Dashboard/report query exists | CRM-owned read composition over source-owned records | P2 |
| Loyalty | No verified implementation in current tree audit | Dedicated Loyalty capability; CRM integration only | Later |
| Support/cases | No verified implementation in current tree audit | Support capability; CRM integration only | Later |
| Contracts | No verified implementation in current tree audit | Document/Contract capability; CRM references | Later |
| AI insights | Lead scoring port exists; implementation/contract needs review | Optional intelligence provider, never core dependency | Later |

## Shared dependencies

| Dependency | CRM use | Boundary |
|---|---|---|
| numou-foundation | Base types, tenant/runtime primitives, shared contracts | No CRM-specific duplication |
| numou-ecosystem | Canonical Party and organization identity | Party association through application port |
| numou-identity | User/actor references | No user/authentication master duplication |
| numou-finance | Money, credit and financial records | No CRM-owned ledger or string-based monetary model |
| numou-workflow | Reusable workflow execution | CRM exposes business events/commands |
| numou-messaging | Email, SMS, WhatsApp and notification delivery | CRM does not own transport delivery |
| numou-history | Durable cross-capability history/audit | CRM emits domain facts; no competing audit store |
| numou-document | Proposals, contracts and attachments | CRM stores references and lifecycle links |

## Optional composition profiles

- `crm-core`: customer relationship, lead, account, opportunity.
- `crm-sales`: crm-core plus territory, referral, sales activity and forecasting.
- `crm-engagement`: crm-core plus activity and Messaging integration.
- `crm-enterprise`: selected CRM capabilities plus Ecosystem, Identity, Finance, Workflow, History and Document integrations.

Profiles are composition guidance, not new Maven modules. A product should only include the capabilities it needs.

# M9 — Atomic and Idempotent Lead Conversion

Status: implementation prepared for review.
Date: 2026-12-30

## Invariants

1. A lead can be converted at most once per tenant.
2. An idempotency key identifies one conversion request within a tenant.
3. Reusing a key with a different lead or conversion payload is a conflict.
4. Replaying the same key and payload returns the original Customer ID and does not create another Customer or outbox event.
5. Customer creation, Lead transition, durable conversion outcome and outbox append share one CRM database transaction.
6. A failed transaction leaves none of those writes committed.
7. Tenant identity comes from the verified runtime context, never from the request.

## Implementation

- Added `LeadConversion` and the `LeadConversionRepository` port.
- Added a tenant-scoped JPA adapter and Flyway V21.
- V21 enforces unique `(tenant_id, idempotency_key)` and `(tenant_id, lead_id)`, plus composite tenant-safe foreign keys to the Lead and Customer rows.
- Reworked `ConvertLeadHandler` to execute inside the shared Foundation `UnitOfWork`.
- The handler writes the Customer, transitions and saves the Lead, persists the conversion outcome, and appends `crm.lead.converted` to the configured EventPublisher/outbox before transaction commit.
- Added the versioned `CrmLeadConverted` integration contract and explicit mapping in `CrmBusinessEventMapper`, so the optional shared Reliability outbox provider accepts this event rather than rejecting it as an unknown schema.
- Unique constraints arbitrate concurrent requests. A losing transaction rolls back; after rollback the handler resolves a committed replay or returns a conflict for a second key.
- The REST endpoint requires an `Idempotency-Key` header (1–200 characters). The request fingerprint prevents one key being reused with a changed lead/currency/payment-terms/credit-limit payload.
- The command builder retains a deterministic lead-scoped fallback for existing internal callers; external REST clients must provide the header.

## Identity and Party association

Conversion creates a CRM commercial relationship only. It does not infer canonical Party identity from name, email, phone, company or tax ID, and does not create a Party association. If a canonical Party is known, the caller uses the explicit Customer–Party association operation from M8. This avoids mixing identity resolution or remote Ecosystem lookup into the CRM conversion transaction.

## Validation

- Added PostgreSQL-backed tests for tenant-scoped reads, unique lead conversion, and rollback of the conversion outcome when the enclosing transaction fails.
- CI must validate Maven compilation, Flyway V21 and PostgreSQL integration tests.
- No test pass is claimed until the GitHub Actions run completes successfully.

## Existing converted leads

V21 does not infer or backfill conversion outcomes for leads already marked `CONVERTED` before deployment. Those rows may have been created under the previous non-atomic flow and cannot safely be matched to a Customer by email, name or company. Before enabling strict retry semantics in an existing production tenant, reconcile historical converted leads against known Customer records and populate an audited conversion ledger, or explicitly classify them as legacy/unreconciled. Do not run an automatic fuzzy match.

-- V19: make pending outbox scans efficient without changing legacy-row semantics.
--
-- tenant_id remains nullable while historical outbox ownership is reconciled.
-- New publisher writes require a verified tenant scope. The partial index
-- excludes processed and unassigned legacy rows and supports tenant-scoped
-- pending scans ordered by creation time with a stable ID tie-breaker.
create index if not exists idx_crm_outbox_pending_tenant_created
    on crm_outbox (tenant_id, created_at, id)
    where processed = false and tenant_id is not null;

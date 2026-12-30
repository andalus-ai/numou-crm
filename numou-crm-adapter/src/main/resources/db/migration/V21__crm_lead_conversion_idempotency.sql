-- Durable conversion outcomes make retries replay-safe. Both unique constraints
-- are tenant-scoped: one request key has one outcome and one lead converts once.
create unique index if not exists ux_crm_leads_id_tenant
    on crm_leads (id, tenant_id);

create table if not exists crm_lead_conversions (
    id uuid primary key,
    tenant_id uuid not null,
    idempotency_key varchar(200) not null,
    lead_id uuid not null,
    customer_id uuid not null,
    request_fingerprint varchar(64) not null,
    converted_at timestamp with time zone not null,
    active boolean not null default true,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone,
    version bigint,
    constraint uq_crm_lead_conversion_tenant_key unique (tenant_id, idempotency_key),
    constraint uq_crm_lead_conversion_tenant_lead unique (tenant_id, lead_id),
    constraint fk_crm_lead_conversion_lead
        foreign key (lead_id, tenant_id)
        references crm_leads (id, tenant_id),
    constraint fk_crm_lead_conversion_customer
        foreign key (customer_id, tenant_id)
        references crm_customers (id, tenant_id)
);

create index if not exists ix_crm_lead_conversion_customer
    on crm_lead_conversions (tenant_id, customer_id);

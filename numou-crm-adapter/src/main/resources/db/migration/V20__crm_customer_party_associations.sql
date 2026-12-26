-- A CRM customer belongs to exactly one canonical Party within its tenant.
-- A Party may have multiple CRM customer relationships, including multiple
-- relationships in the same tenant. No global or tenant-local Party uniqueness
-- is imposed.
--
-- The composite customer FK prevents an association from claiming a different
-- tenant from the referenced CRM customer. Party remains Ecosystem-owned and
-- is deliberately not protected by a CRM-owned cross-capability FK.

create unique index if not exists ux_crm_customers_id_tenant
    on crm_customers (id, tenant_id);

create table if not exists crm_customer_party_associations (
    id uuid primary key,
    tenant_id uuid not null,
    customer_id uuid not null,
    party_id uuid not null,
    associated_at timestamp with time zone not null,
    active boolean not null default true,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone,
    version bigint,
    constraint uq_crm_customer_party_customer unique (tenant_id, customer_id),
    constraint fk_crm_customer_party_customer
        foreign key (customer_id, tenant_id)
        references crm_customers (id, tenant_id)
        on delete cascade
);

create index if not exists ix_crm_customer_party_party
    on crm_customer_party_associations (tenant_id, party_id);

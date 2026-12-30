package tech.kayys.numou.crm.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import tech.kayys.numou.foundation.persistence.BaseEntity;

import java.time.Instant;
import java.util.UUID;

/** JPA row for the durable, tenant-scoped lead conversion outcome. */
@Entity
@Table(name = "crm_lead_conversions", indexes = {
        @Index(name = "ux_crm_lead_conversion_tenant_key", columnList = "tenant_id, idempotency_key", unique = true),
        @Index(name = "ux_crm_lead_conversion_tenant_lead", columnList = "tenant_id, lead_id", unique = true)
})
public class LeadConversionEntity extends BaseEntity {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    public UUID tenantId;

    @Column(name = "idempotency_key", nullable = false, length = 200, updatable = false)
    public String idempotencyKey;

    @Column(name = "lead_id", nullable = false, updatable = false)
    public UUID leadId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    public UUID customerId;

    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    public String requestFingerprint;

    @Column(name = "converted_at", nullable = false, updatable = false)
    public Instant convertedAt;
}

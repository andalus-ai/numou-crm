package tech.kayys.numou.crm.infrastructure.persistence.entity;

import tech.kayys.numou.foundation.persistence.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Persistence representation of a CRM relationship to a canonical Party.
 * A Party may be related to multiple CRM customers in the same tenant.
 */
@Entity
@Table(name = "crm_customer_party_associations", indexes = {
        @Index(name = "ux_crm_customer_party_customer", columnList = "tenant_id, customer_id", unique = true),
        @Index(name = "ix_crm_customer_party_party", columnList = "tenant_id, party_id")
})
public class CustomerPartyAssociationEntity extends BaseEntity {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    public UUID tenantId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    public UUID customerId;

    @Column(name = "party_id", nullable = false, updatable = false)
    public UUID partyId;

    @Column(name = "associated_at", nullable = false, updatable = false)
    public Instant associatedAt;
}

package tech.kayys.numou.crm.infrastructure.messaging;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.domain.event.AccountRelationshipCreated;
import tech.kayys.numou.crm.domain.event.lead.LeadConverted;
import tech.kayys.numou.crm.domain.event.referral.ReferralCreated;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmAccountRelationshipCreated;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmLeadConverted;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmReferralCreated;
import tech.kayys.numou.event.domain.EventEnvelope;
import tech.kayys.numou.event.domain.identifier.EventId;
import tech.kayys.numou.event.domain.valueobject.EventVersion;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CrmBusinessEventMapperTest {

    @Test
    void referralMappingPreservesIdentityOccurrenceAndVerifiedTenant() {
        UUID eventId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-12-17T03:00:00Z");
        ReferralCreated source = new ReferralCreated(
                eventId, occurredAt, UUID.randomUUID(), UUID.randomUUID(),
                "customer@example.test", "PARTNER", "REF-123", 1_797_487_200_000L);

        EventEnvelope<?> envelope = CrmBusinessEventMapper.toEnvelope(source, tenantId);

        assertEquals(EventId.of(eventId), envelope.metadata().eventId());
        assertEquals(tenantId, envelope.metadata().tenantId());
        assertEquals(occurredAt.toString(), envelope.metadata().occurredAt());
        assertEquals("crm.referral.created", envelope.eventType());
        assertEquals(EventVersion.V1, envelope.envelopeVersion());
        assertEquals(source, new ReferralCreated(
                ((CrmReferralCreated) envelope.payload()).eventId(),
                ((CrmReferralCreated) envelope.payload()).occurredAt(),
                ((CrmReferralCreated) envelope.payload()).referralId(),
                ((CrmReferralCreated) envelope.payload()).referrerAccountId(),
                ((CrmReferralCreated) envelope.payload()).target(),
                ((CrmReferralCreated) envelope.payload()).type(),
                ((CrmReferralCreated) envelope.payload()).code(),
                ((CrmReferralCreated) envelope.payload()).timestampMillis()));
    }

    @Test
    void accountRelationshipMappingUsesStableVersionedContract() {
        UUID eventId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-12-17T03:01:00Z");
        AccountRelationshipCreated source = new AccountRelationshipCreated(
                eventId, occurredAt, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "PARTNER", 1_797_487_260_000L);

        EventEnvelope<?> envelope = CrmBusinessEventMapper.toEnvelope(source, tenantId);

        assertEquals(EventId.of(eventId), envelope.metadata().eventId());
        assertEquals(tenantId, envelope.metadata().tenantId());
        assertEquals(occurredAt.toString(), envelope.metadata().occurredAt());
        assertEquals("crm.account.relationship.created", envelope.eventType());
        assertEquals(EventVersion.V1, envelope.envelopeVersion());
        assertNotNull(envelope.payload());
        assertEquals(source.eventId(), ((CrmAccountRelationshipCreated) envelope.payload()).eventId());
        assertEquals(source.relationshipId(), ((CrmAccountRelationshipCreated) envelope.payload()).relationshipId());
    }
    @Test
    void leadConversionMappingUsesStableVersionedContract() {
        UUID eventId = UUID.randomUUID();
        UUID leadId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-12-30T03:00:00Z");
        LeadConverted source = new LeadConverted(
                eventId, occurredAt, leadId, customerId, occurredAt.toEpochMilli());

        EventEnvelope<?> envelope = CrmBusinessEventMapper.toEnvelope(source, tenantId);

        assertEquals(EventId.of(eventId), envelope.metadata().eventId());
        assertEquals(tenantId, envelope.metadata().tenantId());
        assertEquals(occurredAt.toString(), envelope.metadata().occurredAt());
        assertEquals("crm.lead.converted", envelope.eventType());
        assertEquals(EventVersion.V1, envelope.envelopeVersion());
        CrmLeadConverted payload = (CrmLeadConverted) envelope.payload();
        assertEquals(leadId, payload.leadId());
        assertEquals(customerId, payload.customerId());
    }

}

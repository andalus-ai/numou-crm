package tech.kayys.numou.crm.infrastructure.messaging;

import tech.kayys.numou.crm.domain.event.AccountRelationshipCreated;
import tech.kayys.numou.crm.domain.event.lead.LeadConverted;
import tech.kayys.numou.crm.domain.event.referral.ReferralCreated;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmAccountRelationshipCreated;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmLeadConverted;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmReferralCreated;
import tech.kayys.numou.event.domain.BusinessEvent;
import tech.kayys.numou.event.domain.EventEnvelope;
import tech.kayys.numou.event.domain.identifier.EventId;
import tech.kayys.numou.event.domain.valueobject.EventMetadata;
import tech.kayys.numou.foundation.domain.event.DomainEvent;

import java.util.UUID;

/**
 * Explicit allowlist from private CRM domain events to versioned ecosystem contracts.
 * Unknown domain events are rejected rather than silently published as unstable schemas.
 */
final class CrmBusinessEventMapper {

    private CrmBusinessEventMapper() {
    }

    static EventEnvelope<? extends BusinessEvent> toEnvelope(DomainEvent event, UUID tenantId) {
        if (event instanceof LeadConverted lead) {
            var payload = new CrmLeadConverted(
                    lead.eventId(), lead.occurredAt(), lead.leadId(),
                    lead.customerId(), lead.timestampMillis());
            return EventEnvelope.of(metadata(lead.eventId(), lead.occurredAt(), tenantId), payload);
        }
        if (event instanceof ReferralCreated referral) {
            var payload = new CrmReferralCreated(
                    referral.eventId(), referral.occurredAt(), referral.referralId(),
                    referral.referrerAccountId(), referral.target(), referral.type(),
                    referral.code(), referral.timestampMillis());
            return EventEnvelope.of(metadata(referral.eventId(), referral.occurredAt(), tenantId), payload);
        }
        if (event instanceof AccountRelationshipCreated relationship) {
            var payload = new CrmAccountRelationshipCreated(
                    relationship.eventId(), relationship.occurredAt(), relationship.relationshipId(),
                    relationship.sourceAccountId(), relationship.targetAccountId(),
                    relationship.relationshipType(), relationship.timestampMillis());
            return EventEnvelope.of(metadata(relationship.eventId(), relationship.occurredAt(), tenantId), payload);
        }
        throw new IllegalArgumentException("CRM event is not approved for ecosystem publication: "
                + (event == null ? "null" : event.getClass().getName()));
    }

    private static EventMetadata metadata(java.util.UUID eventId, java.time.Instant occurredAt, UUID tenantId) {
        return new EventMetadata(
                EventId.of(eventId),
                null,
                null,
                tenantId,
                null,
                null,
                occurredAt.toString(),
                null);
    }
}

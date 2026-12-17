package tech.kayys.numou.crm.infrastructure.messaging.contract;

import tech.kayys.numou.event.domain.BusinessEvent;
import tech.kayys.numou.event.domain.valueobject.EventVersion;

import java.time.Instant;
import java.util.UUID;

/** Public, versioned CRM account-relationship-created integration contract. */
public record CrmAccountRelationshipCreated(
        UUID eventId,
        Instant occurredAt,
        UUID relationshipId,
        UUID sourceAccountId,
        UUID targetAccountId,
        String relationshipType,
        long timestampMillis) implements BusinessEvent {

    @Override
    public String eventType() {
        return "crm.account.relationship.created";
    }

    @Override
    public EventVersion eventVersion() {
        return EventVersion.V1;
    }
}

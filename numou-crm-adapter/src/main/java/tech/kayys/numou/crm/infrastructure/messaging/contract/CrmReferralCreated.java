package tech.kayys.numou.crm.infrastructure.messaging.contract;

import tech.kayys.numou.event.domain.BusinessEvent;
import tech.kayys.numou.event.domain.valueobject.EventVersion;

import java.time.Instant;
import java.util.UUID;

/** Public, versioned CRM referral-created integration contract. */
public record CrmReferralCreated(
        UUID eventId,
        Instant occurredAt,
        UUID referralId,
        UUID referrerAccountId,
        String target,
        String type,
        String code,
        long timestampMillis) implements BusinessEvent {

    @Override
    public String eventType() {
        return "crm.referral.created";
    }

    @Override
    public EventVersion eventVersion() {
        return EventVersion.V1;
    }
}

package tech.kayys.numou.crm.domain.event.lead;

import tech.kayys.numou.foundation.domain.event.DomainEvent;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Raised after a lead is atomically converted into a CRM customer relationship. */
public record LeadConverted(
        UUID eventId,
        Instant occurredAt,
        UUID leadId,
        UUID customerId,
        long timestampMillis) implements DomainEvent {

    public LeadConverted {
        Objects.requireNonNull(eventId, "eventId cannot be null");
        Objects.requireNonNull(occurredAt, "occurredAt cannot be null");
        Objects.requireNonNull(leadId, "leadId cannot be null");
        Objects.requireNonNull(customerId, "customerId cannot be null");
    }

    public static LeadConverted of(UUID leadId, UUID customerId) {
        Instant now = Instant.now();
        return new LeadConverted(UUID.randomUUID(), now, leadId, customerId, now.toEpochMilli());
    }

    @Override
    public String eventType() {
        return "crm.lead.converted";
    }
}

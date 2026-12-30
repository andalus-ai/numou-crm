package tech.kayys.numou.crm.domain.model;

import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.identifier.LeadId;

import java.time.Instant;
import java.util.Objects;

/** Durable outcome for a one-time lead conversion command. */
public record LeadConversion(
        String idempotencyKey,
        LeadId leadId,
        CustomerId customerId,
        String requestFingerprint,
        Instant convertedAt) {

    public LeadConversion {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
            throw new IllegalArgumentException("Idempotency key must contain 1 to 200 characters");
        }
        Objects.requireNonNull(leadId, "leadId cannot be null");
        Objects.requireNonNull(customerId, "customerId cannot be null");
        if (requestFingerprint == null || !requestFingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("requestFingerprint must be a SHA-256 hex digest");
        }
        Objects.requireNonNull(convertedAt, "convertedAt cannot be null");
    }
}

package tech.kayys.numou.crm.application.api.command;

import tech.kayys.numou.foundation.application.command.Command;
import tech.kayys.numou.crm.domain.identifier.LeadId;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Command to convert a qualified lead to a customer relationship. */
public record ConvertLeadCommand(
        LeadId leadId,
        String currencyCode,
        String paymentTerms,
        String creditLimit,
        String idempotencyKey
) implements Command {

    public ConvertLeadCommand {
        if (leadId == null) throw new IllegalArgumentException("Lead ID cannot be null");
        if (currencyCode == null || currencyCode.isBlank()) {
            throw new IllegalArgumentException("Currency code cannot be empty");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
            throw new IllegalArgumentException("Idempotency-Key must contain 1 to 200 characters");
        }
    }

    /** Compatibility constructor for existing internal callers. */
    public ConvertLeadCommand(LeadId leadId, String currencyCode, String paymentTerms, String creditLimit) {
        this(leadId, currencyCode, paymentTerms, creditLimit,
                "lead-conversion:" + (leadId == null ? "missing" : leadId.getValue()));
    }

    /** Stable digest used to reject reuse of one key for a different request payload. */
    public String requestFingerprint() {
        String canonical = String.join("\n",
                leadId.getValue().toString(),
                currencyCode.trim().toUpperCase(java.util.Locale.ROOT),
                paymentTerms == null ? "" : paymentTerms.trim(),
                creditLimit == null ? "" : creditLimit.trim());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private LeadId leadId;
        private String currencyCode = "USD";
        private String paymentTerms;
        private String creditLimit;
        private String idempotencyKey;

        public Builder leadId(LeadId value) { this.leadId = value; return this; }
        public Builder currencyCode(String value) { this.currencyCode = value; return this; }
        public Builder paymentTerms(String value) { this.paymentTerms = value; return this; }
        public Builder creditLimit(String value) { this.creditLimit = value; return this; }
        public Builder idempotencyKey(String value) { this.idempotencyKey = value; return this; }

        public ConvertLeadCommand build() {
            String key = idempotencyKey;
            if (key == null && leadId != null) key = "lead-conversion:" + leadId.getValue();
            return new ConvertLeadCommand(leadId, currencyCode, paymentTerms, creditLimit, key);
        }
    }
}

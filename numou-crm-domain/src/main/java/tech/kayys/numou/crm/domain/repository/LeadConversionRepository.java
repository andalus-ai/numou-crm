package tech.kayys.numou.crm.domain.repository;

import tech.kayys.numou.crm.domain.identifier.LeadId;
import tech.kayys.numou.crm.domain.model.LeadConversion;

import java.util.Optional;
import java.util.concurrent.CompletionStage;

/** Tenant-scoped persistence port for durable lead conversion outcomes. */
public interface LeadConversionRepository {
    CompletionStage<Optional<LeadConversion>> findByIdempotencyKey(String idempotencyKey);
    CompletionStage<Optional<LeadConversion>> findByLeadId(LeadId leadId);
    CompletionStage<LeadConversion> save(LeadConversion conversion);
}

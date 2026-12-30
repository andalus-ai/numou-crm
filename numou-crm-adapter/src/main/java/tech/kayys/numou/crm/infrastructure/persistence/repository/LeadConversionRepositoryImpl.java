package tech.kayys.numou.crm.infrastructure.persistence.repository;

import io.quarkus.hibernate.reactive.panache.Panache;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.identifier.LeadId;
import tech.kayys.numou.crm.domain.model.LeadConversion;
import tech.kayys.numou.crm.domain.repository.LeadConversionRepository;
import tech.kayys.numou.crm.infrastructure.persistence.entity.LeadConversionEntity;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionStage;

@ApplicationScoped
public class LeadConversionRepositoryImpl implements LeadConversionRepository {

    private final TenantScopeProvider tenantScopeProvider;

    @Inject
    public LeadConversionRepositoryImpl(TenantScopeProvider tenantScopeProvider) {
        this.tenantScopeProvider = Objects.requireNonNull(tenantScopeProvider, "tenantScopeProvider");
    }

    private UUID tenantId() {
        return tenantScopeProvider.requireTenantScope().tenantId().value();
    }

    @Override
    public CompletionStage<Optional<LeadConversion>> findByIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("idempotency key is required");
        }
        UUID tenant = tenantId();
        return Panache.withSession(() -> LeadConversionEntity
                .<LeadConversionEntity>find("tenantId = ?1 and idempotencyKey = ?2", tenant, key)
                .firstResult()
                .map(entity -> entity == null ? Optional.<LeadConversion>empty() : Optional.of(toDomain(entity))))
                .subscribe().asCompletionStage();
    }

    @Override
    public CompletionStage<Optional<LeadConversion>> findByLeadId(LeadId leadId) {
        Objects.requireNonNull(leadId, "leadId");
        UUID tenant = tenantId();
        return Panache.withSession(() -> LeadConversionEntity
                .<LeadConversionEntity>find("tenantId = ?1 and leadId = ?2", tenant, leadId.getValue())
                .firstResult()
                .map(entity -> entity == null ? Optional.<LeadConversion>empty() : Optional.of(toDomain(entity))))
                .subscribe().asCompletionStage();
    }

    @Override
    public CompletionStage<LeadConversion> save(LeadConversion conversion) {
        Objects.requireNonNull(conversion, "conversion");
        UUID tenant = tenantId();
        LeadConversionEntity entity = new LeadConversionEntity();
        entity.id = UUID.randomUUID();
        entity.tenantId = tenant;
        entity.idempotencyKey = conversion.idempotencyKey();
        entity.leadId = conversion.leadId().getValue();
        entity.customerId = conversion.customerId().getValue();
        entity.requestFingerprint = conversion.requestFingerprint();
        entity.convertedAt = conversion.convertedAt();

        return Panache.withTransaction(() -> entity.persist().replaceWith(conversion))
                .subscribe().asCompletionStage();
    }

    private static LeadConversion toDomain(LeadConversionEntity entity) {
        return new LeadConversion(
                entity.idempotencyKey,
                LeadId.of(entity.leadId),
                CustomerId.of(entity.customerId),
                entity.requestFingerprint,
                entity.convertedAt);
    }
}

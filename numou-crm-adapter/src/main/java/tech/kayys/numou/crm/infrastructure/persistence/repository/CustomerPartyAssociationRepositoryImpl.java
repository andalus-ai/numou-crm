package tech.kayys.numou.crm.infrastructure.persistence.repository;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.smallrye.mutiny.Uni;
import tech.kayys.numou.crm.application.tenant.TenantScope;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.model.CustomerPartyAssociation;
import tech.kayys.numou.crm.domain.repository.CustomerPartyAssociationRepository;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CustomerEntity;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CustomerPartyAssociationEntity;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.ecosystem.domain.party.PartyId;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.stream.Collectors;

/**
 * Tenant-scoped persistence adapter. Tenant identity is always resolved from
 * the verified runtime context and never accepted from the association.
 */
@ApplicationScoped
public class CustomerPartyAssociationRepositoryImpl implements CustomerPartyAssociationRepository {

    private final TenantScopeProvider tenantScopeProvider;

    @Inject
    public CustomerPartyAssociationRepositoryImpl(TenantScopeProvider tenantScopeProvider) {
        this.tenantScopeProvider = Objects.requireNonNull(tenantScopeProvider, "tenantScopeProvider");
    }

    private UUID tenantId() {
        TenantScope scope = tenantScopeProvider.requireTenantScope();
        return scope.tenantId().value();
    }

    @Override
    public CompletionStage<Optional<CustomerPartyAssociation>> findByCustomerId(CustomerId customerId) {
        Objects.requireNonNull(customerId, "customerId");
        UUID tenant = tenantId();
        return Panache.withSession(() -> CustomerPartyAssociationEntity
                        .<CustomerPartyAssociationEntity>find(
                                "tenantId = ?1 and customerId = ?2", tenant, customerId.getValue())
                        .firstResult()
                        .map(entity -> entity == null
                                ? Optional.<CustomerPartyAssociation>empty()
                                : Optional.of(toDomain(entity))))
                .subscribe().asCompletionStage();
    }

    @Override
    public CompletionStage<List<CustomerPartyAssociation>> findByPartyId(PartyId partyId) {
        Objects.requireNonNull(partyId, "partyId");
        UUID tenant = tenantId();
        return Panache.withSession(() -> CustomerPartyAssociationEntity
                        .<CustomerPartyAssociationEntity>list(
                                "tenantId = ?1 and partyId = ?2", tenant, partyId.value())
                        .map(entities -> entities.stream().map(this::toDomain).collect(Collectors.toUnmodifiableList())))
                .subscribe().asCompletionStage();
    }

    @Override
    public CompletionStage<CustomerPartyAssociation> save(CustomerPartyAssociation association) {
        Objects.requireNonNull(association, "association");
        UUID tenant = tenantId();
        UUID customerId = association.customerId().getValue();

        CustomerPartyAssociationEntity entity = new CustomerPartyAssociationEntity();
        entity.id = UUID.randomUUID();
        entity.tenantId = tenant;
        entity.customerId = customerId;
        entity.partyId = association.partyId().value();
        entity.associatedAt = association.associatedAt();

        Uni<CustomerPartyAssociation> write = Panache.withTransaction(() ->
                CustomerEntity.<CustomerEntity>find("id = ?1 and tenantId = ?2", customerId, tenant)
                        .firstResult()
                        .flatMap(customer -> {
                            if (customer == null) {
                                return Uni.createFrom().failure(new SecurityException(
                                        "Customer is not available in the verified tenant"));
                            }
                            return CustomerPartyAssociationEntity
                                    .<CustomerPartyAssociationEntity>find(
                                            "tenantId = ?1 and customerId = ?2", tenant, customerId)
                                    .firstResult()
                                    .flatMap(existing -> {
                                        if (existing != null) {
                                            if (existing.partyId.equals(association.partyId().value())) {
                                                return Uni.createFrom().item(toDomain(existing));
                                            }
                                            return Uni.createFrom().failure(new IllegalStateException(
                                                    "Customer is already associated with a different Party"));
                                        }
                                        return entity.persist().replaceWith(association);
                                    });
                        }));

        // A concurrent first association can race after the read. The unique
        // tenant/customer constraint is authoritative; re-read after rollback
        // so an identical concurrent request is idempotent.
        return write.onFailure(PersistenceException.class).recoverWithUni(failure ->
                        Uni.createFrom().completionStage(findByCustomerId(association.customerId()))
                                .flatMap(existing -> {
                                    if (existing.isPresent()) {
                                        if (existing.get().partyId().equals(association.partyId())) {
                                            return Uni.createFrom().item(existing.get());
                                        }
                                        return Uni.createFrom().failure(new IllegalStateException(
                                                "Customer is already associated with a different Party", failure));
                                    }
                                    return Uni.createFrom().failure(failure);
                                }))
                .subscribe().asCompletionStage();
    }

    private CustomerPartyAssociation toDomain(CustomerPartyAssociationEntity entity) {
        return new CustomerPartyAssociation(
                CustomerId.of(entity.customerId),
                PartyId.of(entity.partyId),
                entity.associatedAt);
    }
}

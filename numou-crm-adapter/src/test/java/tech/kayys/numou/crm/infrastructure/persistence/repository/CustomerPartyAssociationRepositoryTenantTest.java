package tech.kayys.numou.crm.infrastructure.persistence.repository;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectMock;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.application.tenant.TenantScope;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.model.Customer;
import tech.kayys.numou.crm.domain.model.CustomerPartyAssociation;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CustomerEntity;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.ecosystem.domain.party.PartyId;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/** PostgreSQL-backed tests for tenant isolation and association cardinality. */
@QuarkusTest
class CustomerPartyAssociationRepositoryTenantTest {

    @Inject
    CustomerPartyAssociationRepositoryImpl repository;

    @Inject
    DataSource dataSource;

    @InjectMock
    TenantScopeProvider tenantScopeProvider;

    @BeforeEach
    void cleanAssociations() throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE TABLE crm_customer_party_associations");
            statement.executeUpdate("TRUNCATE TABLE crm_customers CASCADE");
        }
    }

    @Test
    void onePartyCanHaveMultipleCustomerRelationshipsInTheSameTenant() {
        UUID tenant = UUID.randomUUID();
        PartyId partyId = PartyId.generate();
        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenant)));

        CustomerId first = persistCustomer(tenant);
        CustomerId second = persistCustomer(tenant);

        repository.save(association(first, partyId)).toCompletableFuture().join();
        repository.save(association(second, partyId)).toCompletableFuture().join();

        List<CustomerPartyAssociation> associations =
                repository.findByPartyId(partyId).toCompletableFuture().join();
        assertEquals(2, associations.size());
    }

    @Test
    void associationLookupDoesNotCrossTenantBoundaries() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        PartyId partyId = PartyId.generate();

        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenantA)));
        CustomerId customerA = persistCustomer(tenantA);
        repository.save(association(customerA, partyId)).toCompletableFuture().join();

        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenantB)));
        assertEquals(List.of(), repository.findByPartyId(partyId).toCompletableFuture().join());
        assertEquals(java.util.Optional.empty(),
                repository.findByCustomerId(customerA).toCompletableFuture().join());
    }

    @Test
    void customerCannotBeReassociatedToDifferentParty() {
        UUID tenant = UUID.randomUUID();
        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenant)));

        CustomerId customerId = persistCustomer(tenant);
        PartyId original = PartyId.generate();
        repository.save(association(customerId, original)).toCompletableFuture().join();

        assertThrows(java.util.concurrent.CompletionException.class, () ->
                repository.save(association(customerId, PartyId.generate())).toCompletableFuture().join());
    }

    private CustomerId persistCustomer(UUID tenant) {
        UUID id = UUID.randomUUID();
        Panache.withTransaction(() -> {
            CustomerEntity entity = new CustomerEntity();
            entity.id = id;
            entity.tenantId = tenant;
            entity.createdAt = Instant.now();
            return entity.persist();
        }).await().indefinitely();
        return CustomerId.of(id);
    }

    private static CustomerPartyAssociation association(CustomerId customerId, PartyId partyId) {
        return new CustomerPartyAssociation(customerId, partyId, Instant.now());
    }
}

package tech.kayys.numou.crm.infrastructure.persistence.repository;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.InjectMock;
import jakarta.inject.Inject;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.application.tenant.TenantScope;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.identifier.LeadId;
import tech.kayys.numou.crm.domain.model.LeadConversion;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CustomerEntity;
import tech.kayys.numou.crm.infrastructure.persistence.entity.LeadEntity;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.crm.domain.valueobject.LeadStatus;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/** PostgreSQL integration tests for durable lead conversion idempotency. */
@QuarkusTest
class LeadConversionRepositoryTenantTest {

    @Inject
    LeadConversionRepositoryImpl repository;

    @Inject
    DataSource dataSource;

    @InjectMock
    TenantScopeProvider tenantScopeProvider;

    @BeforeEach
    void cleanConversionData() throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE TABLE crm_lead_conversions");
            statement.executeUpdate("TRUNCATE TABLE crm_customers CASCADE");
            statement.executeUpdate("TRUNCATE TABLE crm_leads CASCADE");
        }
    }

    @Test
    void storesAndReadsOutcomeOnlyWithinVerifiedTenant() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        LeadId leadId = persistLead(tenantA);
        CustomerId customerId = persistCustomer(tenantA);
        LeadConversion conversion = outcome("key-1", leadId, customerId);

        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenantA)));
        repository.save(conversion).toCompletableFuture().join();

        assertEquals(Optional.of(conversion),
                repository.findByIdempotencyKey("key-1").toCompletableFuture().join());
        assertEquals(Optional.of(conversion),
                repository.findByLeadId(leadId).toCompletableFuture().join());

        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenantB)));
        assertEquals(Optional.empty(),
                repository.findByIdempotencyKey("key-1").toCompletableFuture().join());
        assertEquals(Optional.empty(),
                repository.findByLeadId(leadId).toCompletableFuture().join());
    }

    @Test
    void databaseRejectsSecondOutcomeForTheSameLeadEvenWithAnotherKey() {
        UUID tenant = UUID.randomUUID();
        LeadId leadId = persistLead(tenant);
        CustomerId firstCustomer = persistCustomer(tenant);
        CustomerId secondCustomer = persistCustomer(tenant);
        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenant)));

        repository.save(outcome("key-a", leadId, firstCustomer)).toCompletableFuture().join();
        assertThrows(java.util.concurrent.CompletionException.class, () ->
                repository.save(outcome("key-b", leadId, secondCustomer)).toCompletableFuture().join());
    }

    @Test
    void conversionOutcomeRollsBackWithItsEnclosingUnitOfWork() {
        UUID tenant = UUID.randomUUID();
        LeadId leadId = persistLead(tenant);
        CustomerId customerId = persistCustomer(tenant);
        when(tenantScopeProvider.requireTenantScope()).thenReturn(new TenantScope(TenantId.of(tenant)));

        assertThrows(RuntimeException.class, () -> Panache.withTransaction(() ->
                Uni.createFrom().completionStage(repository.save(outcome("rollback-key", leadId, customerId)))
                        .flatMap(ignored -> Uni.createFrom().<Void>failure(
                                new IllegalStateException("force rollback"))))
                .await().indefinitely());

        assertEquals(Optional.empty(),
                repository.findByIdempotencyKey("rollback-key").toCompletableFuture().join());
    }

    private LeadId persistLead(UUID tenant) {
        UUID id = UUID.randomUUID();
        Panache.withTransaction(() -> {
            LeadEntity entity = new LeadEntity();
            entity.id = id;
            entity.tenantId = tenant;
            entity.firstName = "Test";
            entity.lastName = "Lead";
            entity.status = LeadStatus.QUALIFIED;
            entity.createdAt = Instant.now();
            return entity.persist();
        }).await().indefinitely();
        return LeadId.of(id);
    }

    private CustomerId persistCustomer(UUID tenant) {
        UUID id = UUID.randomUUID();
        Panache.withTransaction(() -> {
            CustomerEntity entity = new CustomerEntity();
            entity.id = id;
            entity.tenantId = tenant;
            entity.customerNumber = "CUST-" + id.toString().substring(0, 8);
            entity.companyName = "Test Customer";
            entity.createdAt = Instant.now();
            return entity.persist();
        }).await().indefinitely();
        return CustomerId.of(id);
    }

    private static LeadConversion outcome(String key, LeadId leadId, CustomerId customerId) {
        return new LeadConversion(key, leadId, customerId, "a".repeat(64), Instant.now());
    }
}

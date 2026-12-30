package tech.kayys.numou.crm.infrastructure.transaction;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.InjectMock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.application.api.CrmService;
import tech.kayys.numou.crm.application.api.command.ConvertLeadCommand;
import tech.kayys.numou.crm.application.tenant.TenantScope;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.domain.identifier.LeadId;
import tech.kayys.numou.crm.domain.valueobject.LeadStatus;
import tech.kayys.numou.crm.infrastructure.persistence.entity.LeadEntity;
import tech.kayys.numou.foundation.application.event.EventPublisher;
import tech.kayys.numou.foundation.domain.tenant.TenantId;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/** Verifies the customer, lead, conversion ledger and outbox share one transaction. */
@QuarkusTest
class LeadConversionTransactionTest {

    @Inject
    CrmService crmService;

    @Inject
    DataSource dataSource;

    @InjectMock
    TenantScopeProvider tenantScopeProvider;

    @InjectMock
    EventPublisher eventPublisher;

    @Test
    void outboxFailureRollsBackCustomerLeadAndConversionOutcome() throws Exception {
        UUID tenant = UUID.randomUUID();
        UUID lead = UUID.randomUUID();
        when(tenantScopeProvider.requireTenantScope())
                .thenReturn(new TenantScope(TenantId.of(tenant)));
        when(eventPublisher.publish(anyList()))
                .thenReturn(Uni.createFrom().failure(new IllegalStateException("simulated outbox failure")));

        Panache.withTransaction(() -> {
            LeadEntity entity = new LeadEntity();
            entity.id = lead;
            entity.tenantId = tenant;
            entity.firstName = "Grace";
            entity.lastName = "Hopper";
            entity.email = "grace@example.test";
            entity.company = "Compiler Labs";
            entity.status = LeadStatus.QUALIFIED;
            entity.createdAt = Instant.now();
            return entity.persist();
        }).await().indefinitely();

        ConvertLeadCommand command = ConvertLeadCommand.builder()
                .leadId(LeadId.of(lead))
                .currencyCode("USD")
                .idempotencyKey("rollback-" + UUID.randomUUID())
                .build();

        assertThrows(RuntimeException.class,
                () -> crmService.convertLead(command).toCompletableFuture().join());

        assertEquals(0L, count("crm_customers", tenant));
        assertEquals(0L, count("crm_lead_conversions", tenant));
        assertEquals("QUALIFIED", leadStatus(lead, tenant));
    }

    private long count(String table, UUID tenant) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT count(*) FROM " + table + " WHERE tenant_id = ?")) {
            statement.setObject(1, tenant);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }

    private String leadStatus(UUID lead, UUID tenant) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT status FROM crm_leads WHERE id = ? AND tenant_id = ?")) {
            statement.setObject(1, lead);
            statement.setObject(2, tenant);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new AssertionError("lead row disappeared");
                return result.getString(1);
            }
        }
    }
}

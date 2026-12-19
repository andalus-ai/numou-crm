package tech.kayys.numou.crm.infrastructure.messaging;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectMock;
import tech.kayys.numou.crm.application.tenant.TenantScope;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.domain.event.AccountRelationshipCreated;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CrmOutboxEntity;
import tech.kayys.numou.foundation.domain.tenant.TenantId;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * Verifies that the shared PostgreSQL outbox append joins the active CRM
 * Hibernate Reactive transaction rather than committing independently.
 */
@QuarkusTest
class SharedReliabilityOutboxTransactionTest {

    @Inject
    SharedReliabilityCrmOutboxEventPublisher publisher;

    @Inject
    DataSource dataSource;

    @InjectMock
    TenantScopeProvider tenantScopeProvider;

    @BeforeEach
    void clearOutboxes() throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE TABLE platform_outbox");
            statement.executeUpdate("TRUNCATE TABLE crm_outbox");
        }
    }

    @Test
    void aggregateAndSharedOutboxCommitTogether() throws Exception {
        UUID tenantId = UUID.randomUUID();
        when(tenantScopeProvider.requireTenantScope())
                .thenReturn(new TenantScope(TenantId.of(tenantId)));

        Panache.withTransaction(() -> persistAggregateMarker(tenantId)
                .flatMap(ignored -> publisher.publish(java.util.List.of(event())))
                .replaceWithVoid()).await().indefinitely();

        assertEquals(1L, count("crm_outbox"));
        assertEquals(1L, count("platform_outbox"));
        assertEquals(tenantId, platformOutboxTenant());
    }

    @Test
    void aggregateAndSharedOutboxRollbackTogether() throws Exception {
        UUID tenantId = UUID.randomUUID();
        when(tenantScopeProvider.requireTenantScope())
                .thenReturn(new TenantScope(TenantId.of(tenantId)));

        assertThrows(RuntimeException.class, () -> Panache.withTransaction(() ->
                persistAggregateMarker(tenantId)
                        .flatMap(ignored -> publisher.publish(java.util.List.of(event())))
                        .flatMap(ignored -> Uni.createFrom().<Void>failure(
                                new IllegalStateException("force transaction rollback"))))
                .await().indefinitely());

        assertEquals(0L, count("crm_outbox"));
        assertEquals(0L, count("platform_outbox"));
    }

    @Test
    void duplicateEventIdIsIdempotentWithinTheSameTransaction() throws Exception {
        UUID tenantId = UUID.randomUUID();
        when(tenantScopeProvider.requireTenantScope())
                .thenReturn(new TenantScope(TenantId.of(tenantId)));
        AccountRelationshipCreated sameEvent = event();

        Panache.withTransaction(() -> persistAggregateMarker(tenantId)
                .flatMap(ignored -> publisher.publish(java.util.List.of(sameEvent)))
                .flatMap(ignored -> publisher.publish(java.util.List.of(sameEvent))))
                .await().indefinitely();

        assertEquals(1L, count("platform_outbox"));
    }

    private Uni<CrmOutboxEntity> persistAggregateMarker(UUID tenantId) {
        CrmOutboxEntity marker = new CrmOutboxEntity();
        marker.id = UUID.randomUUID();
        marker.tenantId = tenantId.toString();
        marker.aggregateType = "CRM_TRANSACTION_TEST";
        marker.eventType = "crm.transaction.test";
        marker.payload = "aggregate-marker";
        marker.occurredAt = Instant.now();
        marker.processed = false;
        return marker.persist();
    }

    private static AccountRelationshipCreated event() {
        return AccountRelationshipCreated.of(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "TEST_RELATIONSHIP", System.currentTimeMillis());
    }

    private long count(String table) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT count(*) FROM " + table)) {
            result.next();
            return result.getLong(1);
        }
    }

    private UUID platformOutboxTenant() throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT tenant_id FROM platform_outbox LIMIT 1");
             ResultSet result = statement.executeQuery()) {
            if (!result.next()) throw new AssertionError("shared outbox row was not committed");
            return result.getObject(1, UUID.class);
        }
    }
}

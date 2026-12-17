package tech.kayys.numou.crm.infrastructure.messaging;

import io.quarkus.arc.properties.IfBuildProperty;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.event.domain.BusinessEvent;
import tech.kayys.numou.event.domain.EventEnvelope;
import tech.kayys.numou.foundation.domain.event.DomainEvent;
import tech.kayys.numou.reliability.outbox.OutboxEntry;
import tech.kayys.numou.reliability.spi.port.OutboxStorePort;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Optional CRM producer adapter for the platform-owned Reliability outbox.
 * Enable only after dependency resolution and transaction integration tests pass.
 */
@ApplicationScoped
@IfBuildProperty(name = "numou.crm.outbox.provider", stringValue = "reliability")
public class SharedReliabilityCrmOutboxEventPublisher implements tech.kayys.numou.foundation.application.event.EventPublisher {

    private final TenantScopeProvider tenantScopeProvider;
    private final OutboxStorePort outboxStore;

    @Inject
    public SharedReliabilityCrmOutboxEventPublisher(
            TenantScopeProvider tenantScopeProvider,
            OutboxStorePort outboxStore) {
        this.tenantScopeProvider = Objects.requireNonNull(tenantScopeProvider, "tenantScopeProvider");
        this.outboxStore = Objects.requireNonNull(outboxStore, "outboxStore");
    }

    @Override
    public Uni<Void> publish(List<DomainEvent> events) {
        if (events == null || events.isEmpty()) return Uni.createFrom().voidItem();

        // Resolve tenant once for the whole batch; never trust event payload tenant fields.
        UUID tenantId = tenantScopeProvider.requireTenantScope().tenantId().value();
        List<OutboxEntry> entries = new ArrayList<>(events.size());
        for (DomainEvent event : events) {
            EventEnvelope<? extends BusinessEvent> envelope = CrmBusinessEventMapper.toEnvelope(event, tenantId);
            entries.add(OutboxEntry.pending(envelope));
        }
        // Core Reliability uses the active reactive Panache session, allowing this append
        // to participate in the caller's transaction. This must be integration-tested.
        return outboxStore.append(entries);
    }
}

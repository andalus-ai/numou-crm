package tech.kayys.numou.crm.infrastructure.messaging;

import io.smallrye.mutiny.Uni;
import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CrmOutboxEntity;
import tech.kayys.numou.foundation.application.event.EventPublisher;
import tech.kayys.numou.foundation.domain.event.DomainEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link EventPublisher} that writes CRM domain events to the transactional
 * outbox instead of talking to a broker directly.
 *
 * <p>This is a producer-side persistence adapter only. A separate host/platform
 * relay is required to claim rows and deliver them to a broker; no delivery
 * guarantee is implied by a successful outbox insert.</p>
 *
 * <p>Outbox ownership is derived from the same verified tenant scope as CRM
 * repositories. The legacy ambient {@code TenantContext} is intentionally not
 * used because it can be absent, stale, or populated independently of the
 * security layer's verified request context.</p>
 */
@ApplicationScoped
@DefaultBean
public class CrmOutboxEventPublisher implements EventPublisher {

    private final TenantScopeProvider tenantScopeProvider;

    @Inject
    public CrmOutboxEventPublisher(TenantScopeProvider tenantScopeProvider) {
        this.tenantScopeProvider = Objects.requireNonNull(tenantScopeProvider, "tenantScopeProvider");
    }

    @Override
    public Uni<Void> publish(List<DomainEvent> events) {
        if (events == null || events.isEmpty()) {
            return Uni.createFrom().nullItem();
        }
        String tenantId = requireTenantId(tenantScopeProvider);
        List<CrmOutboxEntity> rows = new ArrayList<>(events.size());
        for (DomainEvent event : events) {
            CrmOutboxEntity row = new CrmOutboxEntity();
            row.id = UUID.randomUUID();
            row.tenantId = tenantId;
            row.aggregateType = "Crm";
            row.eventType = event.eventType();
            row.payload = event.toString();
            row.occurredAt = event.occurredAt();
            row.processed = false;
            rows.add(row);
        }
        return CrmOutboxEntity.persist(rows);
    }

    static String requireTenantId(TenantScopeProvider tenantScopeProvider) {
        return tenantScopeProvider.requireTenantScope().tenantId().value().toString();
    }
}

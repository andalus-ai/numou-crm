package tech.kayys.numou.crm.infrastructure.messaging;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.application.tenant.TenantScope;
import tech.kayys.numou.crm.application.tenant.TenantScopeProvider;
import tech.kayys.numou.foundation.domain.tenant.TenantId;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CrmOutboxEventPublisherTest {

    @Test
    void resolvesOutboxOwnershipFromVerifiedTenantScope() {
        UUID expected = UUID.randomUUID();
        TenantScopeProvider provider = () -> new TenantScope(TenantId.of(expected));

        assertEquals(expected.toString(), CrmOutboxEventPublisher.requireTenantId(provider));
    }

    @Test
    void failsClosedWhenTenantScopeIsUnavailable() {
        TenantScopeProvider provider = () -> {
            throw new SecurityException("No verified tenant");
        };

        assertThrows(SecurityException.class, () -> CrmOutboxEventPublisher.requireTenantId(provider));
    }
}

package tech.kayys.numou.crm.infrastructure.messaging;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import io.quarkus.runtime.StartupEvent;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmAccountRelationshipCreated;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmLeadConverted;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmReferralCreated;
import tech.kayys.numou.reliability.adapter.json.EventTypeRegistry;

/**
 * Registers CRM integration contracts in the shared platform registry for
 * adapter integration tests. The registry and serializer remain owned by the
 * shared Reliability adapter; CRM only contributes its allowlisted schemas.
 */
@ApplicationScoped
public class SharedReliabilityTestSerializationConfiguration {

    void registerCrmContracts(@Observes StartupEvent ignored, EventTypeRegistry registry) {
        registry.register("crm.account.relationship.created", CrmAccountRelationshipCreated.class)
                .register("crm.referral.created", CrmReferralCreated.class)
                .register("crm.lead.converted", CrmLeadConverted.class);
    }
}

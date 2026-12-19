package tech.kayys.numou.crm.infrastructure.messaging;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import tools.jackson.databind.ObjectMapper;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmAccountRelationshipCreated;
import tech.kayys.numou.crm.infrastructure.messaging.contract.CrmReferralCreated;
import tech.kayys.numou.reliability.adapter.json.EventTypeRegistry;
import tech.kayys.numou.reliability.adapter.json.JsonEventSerializer;

/**
 * Explicit event contract registration for the CRM adapter integration-test runtime.
 * Production hosts must register the same contracts in their platform event registry.
 */
@ApplicationScoped
public class SharedReliabilityTestSerializationConfiguration {

    @Produces
    @ApplicationScoped
    EventTypeRegistry crmEventTypeRegistry() {
        return new EventTypeRegistry()
                .register("crm.account.relationship.created", CrmAccountRelationshipCreated.class)
                .register("crm.referral.created", CrmReferralCreated.class);
    }

    @Produces
    @ApplicationScoped
    JsonEventSerializer crmJsonEventSerializer(ObjectMapper mapper, EventTypeRegistry registry) {
        return new JsonEventSerializer(mapper, registry);
    }
}

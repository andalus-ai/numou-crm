package tech.kayys.numou.crm.infrastructure.participant;

import io.quarkus.arc.DefaultBean;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import tech.kayys.numou.ecosystem.application.port.PartyLookupPort;
import tech.kayys.numou.ecosystem.domain.model.Party;
import tech.kayys.numou.ecosystem.domain.party.PartyId;

import java.util.Optional;

/**
 * Fail-closed default for deployments that have not installed an Ecosystem
 * PartyLookupPort provider. A host-provided Ecosystem adapter replaces this
 * bean automatically; CRM never reads Ecosystem tables directly.
 */
@DefaultBean
@ApplicationScoped
public class UnavailablePartyLookupPort implements PartyLookupPort {

    @Override
    public Uni<Optional<Party>> findParty(PartyId partyId) {
        return Uni.createFrom().failure(new IllegalStateException(
                "Ecosystem Party lookup is not configured for this deployment"));
    }
}

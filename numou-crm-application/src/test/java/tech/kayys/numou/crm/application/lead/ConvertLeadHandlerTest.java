package tech.kayys.numou.crm.application.lead;

import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.application.api.command.ConvertLeadCommand;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.identifier.LeadId;
import tech.kayys.numou.crm.domain.model.Customer;
import tech.kayys.numou.crm.domain.model.Lead;
import tech.kayys.numou.crm.domain.model.LeadConversion;
import tech.kayys.numou.crm.domain.repository.CustomerRepository;
import tech.kayys.numou.crm.domain.repository.LeadConversionRepository;
import tech.kayys.numou.crm.domain.repository.LeadRepository;
import tech.kayys.numou.crm.domain.valueobject.LeadStatus;
import tech.kayys.numou.foundation.application.event.EventPublisher;
import tech.kayys.numou.foundation.application.transaction.UnitOfWork;
import tech.kayys.numou.foundation.domain.event.DomainEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Use-case tests for conversion replay and conflicting idempotency requests. */
class ConvertLeadHandlerTest {

    @Test
    void sameKeyAndPayloadReplayTheOriginalCustomerWithoutRepublishing() {
        Fixture fixture = new Fixture();
        ConvertLeadCommand command = fixture.command("request-1", "NET30");

        CustomerId first = fixture.handler.handle(command).await().indefinitely();
        CustomerId replay = fixture.handler.handle(command).await().indefinitely();

        assertEquals(first, replay);
        assertEquals(1, fixture.customers.size());
        assertEquals(1, fixture.conversions.byKey.size());
        assertEquals(1, fixture.events.size());
        assertEquals("crm.lead.converted", fixture.events.get(0).eventType());
        assertEquals(LeadStatus.CONVERTED, fixture.lead.getStatus());
    }

    @Test
    void reusingKeyWithDifferentPayloadIsRejected() {
        Fixture fixture = new Fixture();
        fixture.handler.handle(fixture.command("request-1", "NET30")).await().indefinitely();

        RuntimeException failure = assertThrows(RuntimeException.class, () ->
                fixture.handler.handle(fixture.command("request-1", "NET60")).await().indefinitely());

        assertIllegalStateFailure(failure);
        assertEquals(1, fixture.customers.size());
        assertEquals(1, fixture.events.size());
    }

    @Test
    void aLeadCannotBeConvertedAgainWithAnotherKey() {
        Fixture fixture = new Fixture();
        fixture.handler.handle(fixture.command("request-1", "NET30")).await().indefinitely();

        RuntimeException failure = assertThrows(RuntimeException.class, () ->
                fixture.handler.handle(fixture.command("request-2", "NET30")).await().indefinitely());

        assertIllegalStateFailure(failure);
        assertEquals(1, fixture.customers.size());
        assertEquals(1, fixture.events.size());
    }

    private static void assertIllegalStateFailure(RuntimeException failure) {
        assertTrue(failure instanceof IllegalStateException
                || failure.getCause() instanceof IllegalStateException);
    }

    private static final class Fixture {
        final LeadId leadId = LeadId.of(UUID.randomUUID());
        final Lead lead = qualifiedLead(leadId);
        final Map<CustomerId, Customer> customers = new HashMap<>();
        final MemoryConversionRepository conversions = new MemoryConversionRepository();
        final List<DomainEvent> events = new ArrayList<>();
        final LeadRepository leads = new MemoryLeadRepository(lead);
        final CustomerRepository customerRepository = new MemoryCustomerRepository(customers);
        final UnitOfWork unitOfWork = new UnitOfWork() {
            @Override
            public <R> Uni<R> execute(Supplier<Uni<R>> work) {
                return work.get();
            }
        };
        final EventPublisher publisher = published -> {
            events.addAll(published);
            return Uni.createFrom().voidItem();
        };
        final ConvertLeadHandler handler = new ConvertLeadHandler(
                leads, customerRepository, conversions, publisher, unitOfWork);

        ConvertLeadCommand command(String key, String terms) {
            return ConvertLeadCommand.builder()
                    .leadId(leadId)
                    .currencyCode("USD")
                    .paymentTerms(terms)
                    .idempotencyKey(key)
                    .build();
        }
    }

    private static Lead qualifiedLead(LeadId id) {
        Lead lead = Lead.create(id, "Ada", "Lovelace", "ada@example.test", "REFERRAL");
        lead.setCompany("Analytical Engines Ltd");
        lead.setPhone("+1-555-0100");
        lead.setIndustry("Technology");
        lead.setStatus(LeadStatus.QUALIFIED);
        return lead;
    }

    private static final class MemoryLeadRepository implements LeadRepository {
        private final Map<LeadId, Lead> rows = new HashMap<>();
        MemoryLeadRepository(Lead lead) { rows.put(lead.getId(), lead); }
        public CompletionStage<Lead> save(Lead value) { rows.put(value.getId(), value); return done(value); }
        public CompletionStage<Optional<Lead>> findById(LeadId id) { return done(Optional.ofNullable(rows.get(id))); }
        public CompletionStage<Boolean> existsById(LeadId id) { return done(rows.containsKey(id)); }
        public CompletionStage<Void> delete(Lead value) { rows.remove(value.getId()); return done(null); }
        public CompletionStage<Void> deleteById(LeadId id) { rows.remove(id); return done(null); }
        public CompletionStage<List<Lead>> findByStatus(LeadStatus status) { return done(List.of()); }
        public CompletionStage<List<Lead>> findByEmail(String email) { return done(List.of()); }
        public CompletionStage<List<Lead>> findByAssignedTo(tech.kayys.numou.identity.domain.user.UserId id) { return done(List.of()); }
        public CompletionStage<List<Lead>> findActiveLeads() { return done(List.copyOf(rows.values())); }
        public CompletionStage<List<Lead>> findQualifiedLeads() { return done(List.copyOf(rows.values())); }
        public CompletionStage<List<Lead>> findByScoreGreaterThan(double score) { return done(List.of()); }
        public CompletionStage<Long> countByStatus(LeadStatus status) { return done(0L); }
    }

    private static final class MemoryCustomerRepository implements CustomerRepository {
        private final Map<CustomerId, Customer> rows;
        MemoryCustomerRepository(Map<CustomerId, Customer> rows) { this.rows = rows; }
        public CompletionStage<Customer> save(Customer value) { rows.put(value.getId(), value); return done(value); }
        public CompletionStage<Optional<Customer>> findById(CustomerId id) { return done(Optional.ofNullable(rows.get(id))); }
        public CompletionStage<Boolean> existsById(CustomerId id) { return done(rows.containsKey(id)); }
        public CompletionStage<Void> delete(Customer value) { rows.remove(value.getId()); return done(null); }
        public CompletionStage<Void> deleteById(CustomerId id) { rows.remove(id); return done(null); }
        public CompletionStage<Customer> findByEmail(String email) { return done(null); }
        public CompletionStage<Customer> findByCustomerNumber(String number) { return done(null); }
        public CompletionStage<List<Customer>> findByCompanyName(String name) { return done(List.of()); }
        public CompletionStage<List<Customer>> findByIndustry(String industry) { return done(List.of()); }
        public CompletionStage<List<Customer>> findActiveCustomers() { return done(List.copyOf(rows.values())); }
        public CompletionStage<Boolean> existsByEmail(String email) { return done(false); }
        public CompletionStage<Long> countByIndustry(String industry) { return done(0L); }
    }

    private static final class MemoryConversionRepository implements LeadConversionRepository {
        final Map<String, LeadConversion> byKey = new HashMap<>();
        final Map<LeadId, LeadConversion> byLead = new HashMap<>();
        public CompletionStage<Optional<LeadConversion>> findByIdempotencyKey(String key) {
            return done(Optional.ofNullable(byKey.get(key)));
        }
        public CompletionStage<Optional<LeadConversion>> findByLeadId(LeadId id) {
            return done(Optional.ofNullable(byLead.get(id)));
        }
        public CompletionStage<LeadConversion> save(LeadConversion value) {
            if (byKey.containsKey(value.idempotencyKey()) || byLead.containsKey(value.leadId())) {
                return CompletableFuture.failedFuture(new IllegalStateException("unique conversion constraint"));
            }
            byKey.put(value.idempotencyKey(), value);
            byLead.put(value.leadId(), value);
            return done(value);
        }
    }

    private static <T> CompletionStage<T> done(T value) {
        return CompletableFuture.completedFuture(value);
    }
}

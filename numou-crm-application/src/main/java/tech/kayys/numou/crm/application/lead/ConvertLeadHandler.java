package tech.kayys.numou.crm.application.lead;

import io.smallrye.mutiny.Uni;
import tech.kayys.numou.crm.application.api.command.ConvertLeadCommand;
import tech.kayys.numou.crm.domain.event.lead.LeadConverted;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.model.Customer;
import tech.kayys.numou.crm.domain.model.Lead;
import tech.kayys.numou.crm.domain.model.LeadConversion;
import tech.kayys.numou.crm.domain.repository.CustomerRepository;
import tech.kayys.numou.crm.domain.repository.LeadConversionRepository;
import tech.kayys.numou.crm.domain.repository.LeadRepository;
import tech.kayys.numou.crm.domain.valueobject.LeadStatus;
import tech.kayys.numou.foundation.application.command.CommandHandler;
import tech.kayys.numou.foundation.application.event.EventPublisher;
import tech.kayys.numou.foundation.domain.event.DomainEvent;
import tech.kayys.numou.foundation.application.transaction.UnitOfWork;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Converts a lead in one CRM transaction. The conversion ledger's tenant/key
 * and tenant/lead unique constraints arbitrate concurrent retries; the
 * customer, lead update, outcome and outbox append commit or roll back together.
 */
public final class ConvertLeadHandler implements CommandHandler<ConvertLeadCommand, CustomerId> {

    private final LeadRepository leadRepository;
    private final CustomerRepository customerRepository;
    private final LeadConversionRepository conversionRepository;
    private final EventPublisher eventPublisher;
    private final UnitOfWork unitOfWork;

    public ConvertLeadHandler(
            LeadRepository leadRepository,
            CustomerRepository customerRepository,
            LeadConversionRepository conversionRepository,
            EventPublisher eventPublisher,
            UnitOfWork unitOfWork) {
        this.leadRepository = Objects.requireNonNull(leadRepository, "leadRepository");
        this.customerRepository = Objects.requireNonNull(customerRepository, "customerRepository");
        this.conversionRepository = Objects.requireNonNull(conversionRepository, "conversionRepository");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher");
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public Uni<CustomerId> handle(ConvertLeadCommand command) {
        Objects.requireNonNull(command, "command");
        Uni<CustomerId> conversion = unitOfWork.execute(() ->
                Uni.createFrom().completionStage(
                                conversionRepository.findByIdempotencyKey(command.idempotencyKey()))
                        .flatMap(byKey -> {
                            if (byKey.isPresent()) {
                                return replayOrReject(byKey.get(), command);
                            }
                            return Uni.createFrom().completionStage(
                                            conversionRepository.findByLeadId(command.leadId()))
                                    .flatMap(byLead -> {
                                        if (byLead.isPresent()) {
                                            return Uni.createFrom().failure(new IllegalStateException(
                                                    "Lead has already been converted with another idempotency key"));
                                        }
                                        return Uni.createFrom().completionStage(leadRepository.findById(command.leadId()))
                                                .flatMap(optional -> convertLoadedLead(optional, command));
                                    });
                        }));

        // A concurrent request can lose on either unique constraint. Its
        // transaction (including customer/lead/outbox writes) rolls back;
        // after rollback, resolve the committed outcome and replay only if the
        // same key and request fingerprint were used.
        return conversion.onFailure().recoverWithUni(failure ->
                Uni.createFrom().completionStage(
                                conversionRepository.findByIdempotencyKey(command.idempotencyKey()))
                        .flatMap(existing -> {
                            if (existing.isPresent()) {
                                return replayOrReject(existing.get(), command);
                            }
                            return Uni.createFrom().completionStage(
                                            conversionRepository.findByLeadId(command.leadId()))
                                    .flatMap(byLead -> byLead.isPresent()
                                            ? Uni.createFrom().<CustomerId>failure(new IllegalStateException(
                                                    "Lead has already been converted by a concurrent request", failure))
                                            : Uni.createFrom().<CustomerId>failure(failure));
                        }));
    }

    private Uni<CustomerId> convertLoadedLead(
            Optional<Lead> optional,
            ConvertLeadCommand command) {
        Lead lead = optional.orElseThrow(
                () -> new IllegalArgumentException("Lead not found: " + command.leadId()));
        Customer customer = toCustomer(lead, command);
        lead.changeStatus(LeadStatus.CONVERTED);

        return Uni.createFrom().completionStage(customerRepository.save(customer))
                .flatMap(savedCustomer -> Uni.createFrom().completionStage(leadRepository.save(lead))
                        .flatMap(savedLead -> {
                            LeadConversion outcome = new LeadConversion(
                                    command.idempotencyKey(),
                                    command.leadId(),
                                    savedCustomer.getId(),
                                    command.requestFingerprint(),
                                    Instant.now());
                            return Uni.createFrom().completionStage(conversionRepository.save(outcome))
                                    .flatMap(saved -> {
                                        DomainEvent event = LeadConverted.of(
                                                command.leadId().getValue(), savedCustomer.getId().getValue());
                                        return eventPublisher.publish(List.of(event))
                                                .replaceWith(savedCustomer.getId());
                                    });
                        }));
    }

    private Uni<CustomerId> replayOrReject(LeadConversion existing, ConvertLeadCommand command) {
        if (!existing.leadId().equals(command.leadId())) {
            return Uni.createFrom().failure(new IllegalStateException(
                    "Idempotency-Key has already been used for a different lead"));
        }
        if (!existing.requestFingerprint().equals(command.requestFingerprint())) {
            return Uni.createFrom().failure(new IllegalStateException(
                    "Idempotency-Key was reused with a different conversion payload"));
        }
        return Uni.createFrom().item(existing.customerId());
    }

    private static Customer toCustomer(Lead lead, ConvertLeadCommand command) {
        CustomerId customerId = CustomerId.generate();
        String companyName = lead.getCompany() != null && !lead.getCompany().isBlank()
                ? lead.getCompany() : lead.getFullName();

        Customer customer = Customer.create(
                customerId, customerNumber(customerId), companyName,
                lead.getEmail(), command.currencyCode().trim().toUpperCase(java.util.Locale.ROOT));
        customer.setFirstName(lead.getFirstName());
        customer.setLastName(lead.getLastName());
        customer.setPhone(lead.getPhone());
        customer.setIndustry(lead.getIndustry());
        customer.setPaymentTerms(normalizeOptional(command.paymentTerms()));
        customer.setCreditLimit(normalizeOptional(command.creditLimit()));
        return customer;
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String customerNumber(CustomerId customerId) {
        return "CUST-" + customerId.getValue().toString().substring(0, 8).toUpperCase();
    }
}

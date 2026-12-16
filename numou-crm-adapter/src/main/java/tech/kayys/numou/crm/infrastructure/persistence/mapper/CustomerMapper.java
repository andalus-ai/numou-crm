package tech.kayys.numou.crm.infrastructure.persistence.mapper;

import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.model.Customer;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CustomerEntity;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collections;
import java.util.stream.Collectors;

/**
 * Mapper between Customer domain model and persistence entity.
 *
 * <p>Customer-owned contact/address collections must be mapped in both
 * directions. Omitting either direction silently loses nested customer data
 * during create, update, or reload operations.</p>
 */
@ApplicationScoped
public class CustomerMapper {

    public CustomerEntity toEntity(Customer customer) {
        if (customer == null) {
            return null;
        }

        CustomerEntity entity = new CustomerEntity();
        if (customer.getId() != null) {
            entity.id = customer.getId().getValue();
        }
        entity.customerNumber = customer.getCustomerNumber();
        entity.companyName = customer.getCompanyName();
        entity.firstName = customer.getFirstName();
        entity.lastName = customer.getLastName();
        entity.email = customer.getEmail();
        entity.phone = customer.getPhone();
        entity.address = customer.getAddress();
        entity.city = customer.getCity();
        entity.state = customer.getState();
        entity.postalCode = customer.getPostalCode();
        entity.country = customer.getCountry();
        entity.industry = customer.getIndustry();
        entity.website = customer.getWebsite();
        entity.taxId = customer.getTaxId();
        entity.currencyCode = customer.getCurrencyCode();
        entity.paymentTerms = customer.getPaymentTerms();
        entity.creditLimit = customer.getCreditLimit();
        entity.accountStatus = customer.getAccountStatus();
        entity.notes = customer.getNotes();
        entity.active = customer.isActive();
        entity.createdAt = customer.getCreatedAt();
        entity.updatedAt = customer.getUpdatedAt();
        entity.version = (long) customer.getVersion();

        entity.contacts = customer.getContacts().stream()
                .map(contact -> {
                    CustomerEntity.CustomerContactEntity mapped =
                            new CustomerEntity.CustomerContactEntity();
                    mapped.id = contact.getId();
                    mapped.firstName = contact.getFirstName();
                    mapped.lastName = contact.getLastName();
                    mapped.email = contact.getEmail();
                    mapped.phone = contact.getPhone();
                    mapped.jobTitle = contact.getJobTitle();
                    mapped.department = contact.getDepartment();
                    mapped.primary = contact.isPrimary();
                    mapped.active = contact.isActive();
                    return mapped;
                })
                .collect(Collectors.toList());

        entity.addresses = customer.getAddresses().stream()
                .map(address -> {
                    CustomerEntity.CustomerAddressEntity mapped =
                            new CustomerEntity.CustomerAddressEntity();
                    mapped.id = address.getId();
                    mapped.type = address.getType();
                    mapped.address = address.getAddress();
                    mapped.city = address.getCity();
                    mapped.state = address.getState();
                    mapped.postalCode = address.getPostalCode();
                    mapped.country = address.getCountry();
                    return mapped;
                })
                .collect(Collectors.toList());

        return entity;
    }

    public Customer toDomain(CustomerEntity entity) {
        if (entity == null) {
            return null;
        }

        Customer customer = new Customer(CustomerId.of(entity.id));
        customer.setCustomerNumber(entity.customerNumber);
        customer.setCompanyName(entity.companyName);
        customer.setFirstName(entity.firstName);
        customer.setLastName(entity.lastName);
        customer.setEmail(entity.email);
        customer.setPhone(entity.phone);
        customer.setAddress(entity.address);
        customer.setCity(entity.city);
        customer.setState(entity.state);
        customer.setPostalCode(entity.postalCode);
        customer.setCountry(entity.country);
        customer.setIndustry(entity.industry);
        customer.setWebsite(entity.website);
        customer.setTaxId(entity.taxId);
        customer.setCurrencyCode(entity.currencyCode);
        customer.setPaymentTerms(entity.paymentTerms);
        customer.setCreditLimit(entity.creditLimit);
        customer.setAccountStatus(entity.accountStatus);
        customer.setNotes(entity.notes);
        customer.setActive(entity.active);
        customer.setCreatedAt(entity.createdAt);
        customer.setUpdatedAt(entity.updatedAt);
        customer.setVersion(entity.version != null ? entity.version.intValue() : 0);

        customer.setContacts((entity.contacts == null ? Collections.<CustomerEntity.CustomerContactEntity>emptyList() : entity.contacts)
                .stream()
                .map(contact -> new Customer.CustomerContact(
                        contact.id,
                        contact.firstName,
                        contact.lastName,
                        contact.email,
                        contact.phone,
                        contact.jobTitle,
                        contact.department,
                        contact.primary,
                        contact.active))
                .collect(Collectors.toList()));

        customer.setAddresses((entity.addresses == null ? Collections.<CustomerEntity.CustomerAddressEntity>emptyList() : entity.addresses)
                .stream()
                .map(address -> new Customer.CustomerAddress(
                        address.id,
                        address.type,
                        address.address,
                        address.city,
                        address.state,
                        address.postalCode,
                        address.country))
                .collect(Collectors.toList()));

        return customer;
    }
}

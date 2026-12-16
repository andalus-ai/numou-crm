package tech.kayys.numou.crm.infrastructure.persistence.mapper;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.crm.domain.identifier.CustomerId;
import tech.kayys.numou.crm.domain.model.Customer;
import tech.kayys.numou.crm.infrastructure.persistence.entity.CustomerEntity;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomerMapperTest {

    private final CustomerMapper mapper = new CustomerMapper();

    @Test
    void mapsMultipleContactsAndAddressesInBothDirections() {
        Customer customer = Customer.create(
                CustomerId.of(UUID.randomUUID()),
                "C-100",
                "Acme Ltd",
                "hello@acme.test",
                "IDR");

        customer.addContact(new Customer.CustomerContact(
                "contact-1", "Ayu", "Putri", "ayu@acme.test",
                "+628111111", "Procurement Manager", "Procurement", true, true));
        customer.addContact(new Customer.CustomerContact(
                "contact-2", "Budi", "Santoso", "budi@acme.test",
                "+628122222", "Finance Manager", "Finance", false, true));
        customer.addAddress(new Customer.CustomerAddress(
                "address-1", "BILLING", "Jl. Merdeka 1",
                "Bandung", "West Java", "40111", "Indonesia"));
        customer.addAddress(new Customer.CustomerAddress(
                "address-2", "SHIPPING", "Jl. Industri 2",
                "Cimahi", "West Java", "40511", "Indonesia"));

        CustomerEntity entity = mapper.toEntity(customer);

        assertEquals(2, entity.contacts.size());
        assertEquals("contact-1", entity.contacts.get(0).id);
        assertEquals("ayu@acme.test", entity.contacts.get(0).email);
        assertTrue(entity.contacts.get(0).primary);
        assertEquals("contact-2", entity.contacts.get(1).id);
        assertFalse(entity.contacts.get(1).primary);

        assertEquals(2, entity.addresses.size());
        assertEquals("address-1", entity.addresses.get(0).id);
        assertEquals("BILLING", entity.addresses.get(0).type);
        assertEquals("address-2", entity.addresses.get(1).id);
        assertEquals("Cimahi", entity.addresses.get(1).city);

        Customer restored = mapper.toDomain(entity);

        assertEquals(2, restored.getContacts().size());
        assertEquals("ayu@acme.test", restored.getContacts().get(0).getEmail());
        assertTrue(restored.getContacts().get(0).isPrimary());
        assertEquals("budi@acme.test", restored.getContacts().get(1).getEmail());
        assertEquals(2, restored.getAddresses().size());
        assertEquals("BILLING", restored.getAddresses().get(0).getType());
        assertTrue(restored.getBillingAddress() != null);
        assertEquals("SHIPPING", restored.getAddresses().get(1).getType());
        assertTrue(restored.getShippingAddress() != null);
    }

    @Test
    void treatsNullPersistenceCollectionsAsEmpty() {
        CustomerEntity entity = new CustomerEntity();
        entity.id = UUID.randomUUID();
        entity.contacts = null;
        entity.addresses = null;

        Customer restored = mapper.toDomain(entity);

        assertNotNull(restored);
        assertTrue(restored.getContacts().isEmpty());
        assertTrue(restored.getAddresses().isEmpty());
    }

    @Test
    void preservesEmptyCollectionsWhenMappingToEntity() {
        Customer customer = Customer.create(
                CustomerId.of(UUID.randomUUID()),
                "C-101",
                "Empty Ltd",
                "contact@empty.test",
                "IDR");

        CustomerEntity entity = mapper.toEntity(customer);

        assertNotNull(entity.contacts);
        assertTrue(entity.contacts.isEmpty());
        assertNotNull(entity.addresses);
        assertTrue(entity.addresses.isEmpty());
    }
}

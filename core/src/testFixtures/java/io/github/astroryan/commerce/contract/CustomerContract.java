package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.paging.Page;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class CustomerContract extends AbstractContract {

    @Test
    void getReturnsTheCustomer() {
        String scenario = "customer-get";
        CommerceClient client = backend().client(scenario);
        String customerId = backend().seedId(Seed.CUSTOMER);
        if (refused(client, Capability.CUSTOMER_GET, () -> client.customers().get(customerId))) {
            return;
        }

        Customer customer = await(client.customers().get(customerId));
        assertThat(customer).isNotNull();
        assertThat(customer.id()).isEqualTo(customerId);
        assertThat(customer.store()).isEqualTo(client.store());
        assertOwnPlatformOnly(client, customer.extensions());
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void listReturnsCustomers() {
        String scenario = "customer-list";
        CommerceClient client = backend().client(scenario);
        CustomerQuery query = CustomerQuery.builder().build();
        if (refused(client, Capability.CUSTOMER_LIST, () -> client.customers().list(query))) {
            return;
        }

        Page<Customer> page = await(client.customers().list(query));
        assertThat(page.items()).isNotEmpty();
        assertThat(page.items()).extracting(Customer::id).doesNotHaveDuplicates();
        assertThat(page.items()).allSatisfy(customer -> {
            assertThat(customer.id()).isNotBlank();
            assertThat(customer.store()).isEqualTo(client.store());
        });
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void createThenUpdateThenDelete() {
        String scenario = "customer-create-update-delete";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        CreateCustomer request = backend().sample(CreateCustomer.class);
        if (refused(client, Capability.CUSTOMER_CREATE, () -> client.customers().create(request))) {
            return;
        }

        Customer created = await(client.customers().create(request));
        assertThat(created.id()).isNotBlank();
        assertThat(created.store()).isEqualTo(client.store());
        assertThat(created.email()).isEqualTo(request.email());
        assertThat(await(client.customers().get(created.id())).email()).isEqualTo(request.email());

        UpdateCustomer change = backend().sample(UpdateCustomer.class);
        if (!refused(client, Capability.CUSTOMER_UPDATE, () -> client.customers().update(created.id(), change))) {
            Customer updated = await(client.customers().update(created.id(), change));
            assertThat(updated.id()).isEqualTo(created.id());
            assertThat(updated.email()).as("a field that is not set is left unchanged").isEqualTo(created.email());
            if (change.phone() != null) {
                assertThat(updated.phone()).isEqualTo(change.phone());
            }
            if (change.firstName() != null) {
                assertThat(updated.firstName()).isEqualTo(change.firstName());
            }
            if (change.lastName() != null) {
                assertThat(updated.lastName()).isEqualTo(change.lastName());
            }
            if (change.fullName() != null) {
                assertThat(updated.fullName()).isEqualTo(change.fullName());
            }
        }

        if (!refused(client, Capability.CUSTOMER_DELETE, () -> client.customers().delete(created.id()))) {
            await(client.customers().delete(created.id()));
            assertThat(await(client.customers().get(created.id()))).as("get after delete").isNull();
        }
        backend().verifyRecordedRequests(scenario);
    }
}

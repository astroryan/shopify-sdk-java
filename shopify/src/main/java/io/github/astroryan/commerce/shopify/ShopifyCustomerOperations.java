package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CustomerOperations;
import io.github.astroryan.commerce.extension.CustomerExtension;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.CountryCode;
import io.github.astroryan.commerce.shopify.admin.v2026_10.CustomerDeleteInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.CustomerInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.MailingAddressInput;
import io.github.astroryan.commerce.shopify.ext.ShopifyCustomer;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Customers, each operation one request. The writes carry no idempotency key and are not sent again
 * after an HTTP 5xx; Shopify refuses a second customer with the same e-mail address, so a repeated
 * {@code create} after an unknown outcome fails with a validation error when the first one was processed.
 */
final class ShopifyCustomerOperations implements CustomerOperations {

    private final ShopifyCommerceClient client;

    ShopifyCustomerOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Mono<Customer> get(String customerId) {
        return client.call(Capability.CUSTOMER_GET, () -> client.execute(
                AdminQueries.customer(customerId).select(ShopifyMapping::customer))
            .map(customer -> ShopifyMapping.customer(client.store(), customer)));
    }

    @Override
    public Mono<Page<Customer>> list(CustomerQuery query) {
        return client.call(Capability.CUSTOMER_LIST, () -> {
            client.ignoreForeign(query.scope());
            AdminQueries.CustomersQuery customers = AdminQueries.customers()
                .first(ShopifyPageLimits.pageSize(query.pageSize(), ShopifyPageLimits.CUSTOMERS))
                .select(ShopifyMapping::customer);
            if (query.cursor() != null) {
                customers.after(query.cursor());
            }
            return client.page(customers, customer -> ShopifyMapping.customer(client.store(), customer));
        });
    }

    @Override
    public Mono<Customer> create(CreateCustomer request) {
        return client.call(Capability.CUSTOMER_CREATE, () -> {
            CustomerInput.Builder input = input(request.email(), request.phone(), request.fullName(), request.firstName(),
                request.lastName(), request.extensions());
            client.ignoreForeign(request.scope());
            if (request.defaultAddress() != null) {
                // the one way to create a customer with an address in one request; Shopify deprecates it in
                // favour of customerAddressCreate, which would be a second write
                input.addresses(List.of(address(request.defaultAddress())));
            }
            return client.execute(AdminMutations.customerCreate(input.build())
                    .select(payload -> payload.customer(ShopifyMapping::customer)))
                .flatMap(payload -> Mono.justOrEmpty(payload.customer()))
                .map(customer -> ShopifyMapping.customer(client.store(), customer));
        });
    }

    @Override
    public Mono<Customer> update(String customerId, UpdateCustomer request) {
        return client.call(Capability.CUSTOMER_UPDATE, () -> {
            // A field that is null is not written, so Shopify leaves it as it is
            CustomerInput.Builder input = input(request.email(), request.phone(), request.fullName(), request.firstName(),
                request.lastName(), request.extensions()).id(customerId);
            client.ignoreForeign(request.scope());
            if (request.defaultAddress() != null) {
                throw client.invalid("defaultAddress", "cannot be changed with update: Shopify changes addresses with "
                    + "customerAddressUpdate and customerUpdateDefaultAddress, which ShopifyAdminClient offers");
            }
            return client.execute(AdminMutations.customerUpdate(input.build())
                    .select(payload -> payload.customer(ShopifyMapping::customer)))
                .flatMap(payload -> Mono.justOrEmpty(payload.customer()))
                .map(customer -> ShopifyMapping.customer(client.store(), customer))
                .as(updated -> client.required(updated, "customer " + customerId));
        });
    }

    @Override
    public Mono<Void> delete(String customerId) {
        return client.call(Capability.CUSTOMER_DELETE, () -> client.execute(
                AdminMutations.customerDelete(CustomerDeleteInput.builder().id(customerId).build())
                    .select(payload -> payload.deletedCustomerId()))
            .then());
    }

    private CustomerInput.Builder input(String email, String phone, String fullName, String firstName, String lastName,
                                        Extensions<CustomerExtension> extensions) {
        Optional<ShopifyCustomer> shopify = extensions.select(Platform.SHOPIFY, ShopifyCustomer.class, client.ignored);
        if (fullName != null && !fullName.equals(join(firstName, lastName))) {
            throw client.invalid("fullName", "cannot be set: Shopify derives it from firstName and lastName");
        }
        CustomerInput.Builder input = CustomerInput.builder().email(email).phone(phone).firstName(firstName).lastName(lastName);
        shopify.ifPresent(extension -> input.tags(extension.tags()).note(extension.note()));
        return input;
    }

    private static String join(String firstName, String lastName) {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }

    /** Shopify has a first and a last name on an address: the name is split at its last space. */
    private MailingAddressInput address(Address address) {
        MailingAddressInput.Builder input = MailingAddressInput.builder().company(address.company())
            .address1(address.address1()).address2(address.address2()).city(address.city())
            .province(address.province()).zip(address.postalCode()).phone(address.phone());
        if (address.name() != null && !address.name().isBlank()) {
            String name = address.name().trim();
            int space = name.lastIndexOf(' ');
            input.firstName(space < 0 ? null : name.substring(0, space)).lastName(name.substring(space + 1));
        }
        if (address.countryCode() != null) {
            try {
                input.countryCode(CountryCode.valueOf(address.countryCode().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw client.invalid("defaultAddress.countryCode", "is not a country code Shopify knows");
            }
        }
        return input.build();
    }
}

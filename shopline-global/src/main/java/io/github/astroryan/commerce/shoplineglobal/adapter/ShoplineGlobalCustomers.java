package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CustomerOperations;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineglobal.admin.ShoplineGlobalLinkHeader;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.CustomerInformationApi.CreateACustomerRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.CustomerInformationApi.DeleteCustomerInformationRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.CustomerInformationApi.GetACustomerRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.CustomerInformationApi.GetCustomersRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.CustomerInformationApi.UpdateACustomerRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateACustomerBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateACustomerBodyCustomer;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateACustomerBodyCustomerAddressesItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateACustomerBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateACustomerBodyCustomer;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalCustomer;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Customers on Admin REST. SHOPLINE global has a first and a last name and no field for the whole name:
 * {@code fullName} is read as the two joined, and a request that sets only {@code fullName} is refused.
 */
final class ShoplineGlobalCustomers implements CustomerOperations {

    private final ShoplineGlobalContext context;

    ShoplineGlobalCustomers(ShoplineGlobalContext context) {
        this.context = context;
    }

    @Override
    public Mono<Customer> get(String customerId) {
        return context.mono(Capability.CUSTOMER_GET, () -> ShoplineGlobalContext.emptyWhenMissing(context.api.customerInformation()
                .getACustomer(GetACustomerRequest.builder().id(customerId).build()))
            // The specification shows {"customer": {}} for a request SHOPLINE could not resolve
            .filter(response -> response.getCustomer() != null && response.getCustomer().getId() != null)
            .map(response -> ShoplineGlobalCustomerMapper.customer(context, response.getCustomer())));
    }

    /** One page of at most 250 customers; the cursor is the {@code page_info} of SHOPLINE's {@code link} header. */
    @Override
    public Mono<Page<Customer>> list(CustomerQuery query) {
        return context.mono(Capability.CUSTOMER_LIST, () -> {
            context.reportIgnored(query.scope());
            GetCustomersRequest request = GetCustomersRequest.builder()
                .limit(ShoplineGlobalPagingLimits.limit(query.pageSize(), ShoplineGlobalPagingLimits.CUSTOMERS))
                .pageInfo(query.cursor())
                .build();
            return context.api.customerInformation().getCustomersWithResponse(request).map(response -> {
                List<Customer> customers = new ArrayList<>();
                if (response.body() != null && response.body().getCustomers() != null) {
                    response.body().getCustomers().forEach(customer ->
                        customers.add(ShoplineGlobalCustomerMapper.customer(context, customer)));
                }
                return new Page<>(customers, ShoplineGlobalLinkHeader.nextPageInfo(response));
            });
        });
    }

    /**
     * One request. Not sent again after an HTTP 5xx; SHOPLINE refuses a second customer with the same e-mail
     * address, so sending it again by hand is safe.
     */
    @Override
    public Mono<Customer> create(CreateCustomer request) {
        return context.mono(Capability.CUSTOMER_CREATE, () -> {
            Optional<ShoplineGlobalCustomer> extension = context.select(request.extensions(), ShoplineGlobalCustomer.class);
            context.reportIgnored(request.scope());
            requireBothNames(request.fullName(), request.firstName(), request.lastName());
            CreateACustomerBodyCustomer.Builder customer = CreateACustomerBodyCustomer.builder()
                .email(request.email())
                .phone(request.phone())
                .firstName(request.firstName())
                .lastName(request.lastName())
                .note(extension.map(ShoplineGlobalCustomer::note).orElse(null))
                .tags(extension.map(ShoplineGlobalCustomer::tags).orElse(null))
                .acceptsMarketing(extension.map(ShoplineGlobalCustomer::acceptsMarketing).orElse(null));
            if (request.defaultAddress() != null) {
                customer.addresses(List.of(address(request.defaultAddress(), request.firstName(), request.lastName())));
            }
            return context.api.customerInformation().createACustomer(CreateACustomerRequest.builder()
                    .body(CreateACustomerBody.builder().customer(customer.build()).build()).build())
                .map(response -> ShoplineGlobalCustomerMapper.customer(context, response.getCustomer()));
        });
    }

    /**
     * One request that carries only the fields that are set. The default address is not changed here: the
     * update of SHOPLINE global takes a list of addresses without saying whether it replaces or adds, so
     * {@code defaultAddress} is refused; use the customer address operations of the native client.
     */
    @Override
    public Mono<Customer> update(String customerId, UpdateCustomer request) {
        return context.mono(Capability.CUSTOMER_UPDATE, () -> {
            Optional<ShoplineGlobalCustomer> extension = context.select(request.extensions(), ShoplineGlobalCustomer.class);
            context.reportIgnored(request.scope());
            requireBothNames(request.fullName(), request.firstName(), request.lastName());
            if (request.defaultAddress() != null) {
                throw context.invalid("defaultAddress", "cannot be changed through customers().update on SHOPLINE global;"
                    + " use customerAddress() of the native client");
            }
            UpdateACustomerBodyCustomer customer = UpdateACustomerBodyCustomer.builder()
                .email(request.email())
                .phone(request.phone())
                .firstName(request.firstName())
                .lastName(request.lastName())
                .note(extension.map(ShoplineGlobalCustomer::note).orElse(null))
                .tags(extension.map(ShoplineGlobalCustomer::tags).orElse(null))
                .acceptsMarketing(extension.map(ShoplineGlobalCustomer::acceptsMarketing).orElse(null))
                .build();
            return context.api.customerInformation().updateACustomer(UpdateACustomerRequest.builder().id(customerId)
                    .body(UpdateACustomerBody.builder().customer(customer).build()).build())
                .map(response -> ShoplineGlobalCustomerMapper.customer(context, response.getCustomer()));
        });
    }

    @Override
    public Mono<Void> delete(String customerId) {
        return context.mono(Capability.CUSTOMER_DELETE, () -> context.api.customerInformation()
            .deleteCustomerInformation(DeleteCustomerInformationRequest.builder().id(customerId).build()).then());
    }

    // A whole name alone cannot be stored; next to the two names it says nothing new and is not sent
    private void requireBothNames(String fullName, String firstName, String lastName) {
        if (fullName != null && firstName == null && lastName == null) {
            throw context.invalid("fullName", "SHOPLINE global stores a first and a last name; set firstName and lastName");
        }
    }

    private static CreateACustomerBodyCustomerAddressesItem address(Address address, String firstName, String lastName) {
        return CreateACustomerBodyCustomerAddressesItem.builder()
            ._default(true)
            .name(address.name())
            .firstName(firstName)
            .lastName(lastName)
            .company(address.company())
            .address1(address.address1())
            .address2(address.address2())
            .city(address.city())
            .province(address.province())
            .zip(address.postalCode())
            .countryCode(address.countryCode())
            .phone(address.phone())
            .build();
    }
}

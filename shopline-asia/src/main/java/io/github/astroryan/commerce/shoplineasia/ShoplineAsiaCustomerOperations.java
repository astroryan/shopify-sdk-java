package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CustomerOperations;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaCustomer;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPaging;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPagingLimits;
import io.github.astroryan.commerce.shoplineasia.openapi.api.CustomersApi.CreateCustomerRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.CustomersApi.DeleteCustomerRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.CustomersApi.GetCustomerRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.CustomersApi.GetCustomersRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.CustomersApi.UpdateCustomerRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateCustomerBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderDeliveryAddress;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateCustomerBody;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Customers of a SHOPLINE Asia store. A customer has one name field, so {@code firstName} and
 * {@code lastName} are null on a read and are joined on a write when {@code fullName} is not set.
 *
 * <p><b>Phone.</b> The platform keeps a verified mobile phone apart from the other phones and
 * hides the others once the mobile phone is verified. The unified {@code phone} is the mobile
 * phone when the customer has one, otherwise the phone; a write sets the phone, never the mobile
 * phone, whose verification belongs to the customer.
 *
 * <p>Creating a customer sends the customer nothing: the platform's welcome e-mail or SMS, which
 * it sends by default, is switched off unless the request carries
 * {@code ShoplineAsiaCustomer.sendWelcome = true}.
 * No write is sent again after a server error: list by e-mail to see whether a create was processed.
 *
 * Not confirmed with a live store: which of e-mail and phone a create requires; whether an update
 * of {@code delivery_addresses} replaces the customer's whole address book (the adapter therefore
 * refuses {@code defaultAddress} on an update).
 */
final class ShoplineAsiaCustomerOperations implements CustomerOperations {

    private final ShoplineAsiaSupport support;

    ShoplineAsiaCustomerOperations(ShoplineAsiaSupport support) {
        this.support = support;
    }

    @Override
    public Mono<Customer> get(String customerId) {
        return support.call(Capability.CUSTOMER_GET, () -> ShoplineAsiaSupport.emptyWhenMissing(
            support.api.customers().getCustomer(GetCustomerRequest.builder().id(customerId).build())).map(this::customer));
    }

    /** Pages by {@code previous_id}, never by {@code page}. */
    @Override
    public Mono<Page<Customer>> list(CustomerQuery query) {
        return support.call(Capability.CUSTOMER_LIST, () -> {
            query.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            int pageSize = query.pageSize() == null ? ShoplineAsiaPagingLimits.DEFAULT_PER_PAGE : query.pageSize();
            return ShoplineAsiaPaging.page(query.cursor(), pageSize,
                    (previousId, perPage) -> support.api.customers()
                        .getCustomers(GetCustomersRequest.builder().previousId(previousId).perPage(perPage).build())
                        .map(response -> response.getItems() == null
                            ? List.<io.github.astroryan.commerce.shoplineasia.openapi.model.Customer>of() : response.getItems()),
                    io.github.astroryan.commerce.shoplineasia.openapi.model.Customer::getId)
                .map(page -> new Page<>(page.items().stream().map(this::customer).toList(), page.nextCursor()));
        });
    }

    @Override
    public Mono<Customer> create(CreateCustomer request) {
        return support.call(Capability.CUSTOMER_CREATE, () -> {
            ShoplineAsiaCustomer extension = request.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaCustomer.class, support.ignored).orElse(null);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            CreateCustomerBody.Builder body = CreateCustomerBody.builder()
                .name(name(request.fullName(), request.firstName(), request.lastName()))
                .email(request.email())
                .phone(request.phone())
                // always sent: the platform's default is to send its welcome e-mail or SMS
                .sendNotification(extension != null && Boolean.TRUE.equals(extension.sendWelcome()))
                .deliveryAddresses(request.defaultAddress() == null ? null : List.of(address(request.defaultAddress())));
            if (extension != null) {
                body.phoneCountryCode(extension.phoneCountryCode()).tags(extension.tags()).memo(extension.memo())
                    .isMember(extension.member());
            }
            return support.api.customers().createCustomer(CreateCustomerRequest.builder().body(body.build()).build())
                .map(this::customer);
        });
    }

    @Override
    public Mono<Customer> update(String customerId, UpdateCustomer request) {
        return support.call(Capability.CUSTOMER_UPDATE, () -> {
            ShoplineAsiaCustomer extension = request.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaCustomer.class, support.ignored).orElse(null);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (request.phone() != null && (extension == null || extension.phoneCountryCode() == null)) {
                throw support.invalid(Extensions.fieldName(ShoplineAsiaCustomer.class, "phoneCountryCode"),
                    "is required when phone is set: SHOPLINE Asia updates no phone without its calling code");
            }
            if (request.defaultAddress() != null) {
                throw support.invalid("defaultAddress", "an update sends the customer's whole list of delivery addresses; "
                    + "change it with the native updateCustomer");
            }
            UpdateCustomerBody.Builder body = UpdateCustomerBody.builder()
                .name(name(request.fullName(), request.firstName(), request.lastName()))
                .email(request.email())
                .phone(request.phone());
            if (extension != null) {
                body.phoneCountryCode(extension.phoneCountryCode()).tags(extension.tags()).memo(extension.memo())
                    .isMember(extension.member());
            }
            return support.api.customers()
                .updateCustomer(UpdateCustomerRequest.builder().id(customerId).body(body.build()).build())
                .map(this::customer);
        });
    }

    @Override
    public Mono<Void> delete(String customerId) {
        return support.call(Capability.CUSTOMER_DELETE, () -> support.api.customers()
            .deleteCustomer(DeleteCustomerRequest.builder().id(customerId).build()).then());
    }

    private Customer customer(io.github.astroryan.commerce.shoplineasia.openapi.model.Customer customer) {
        boolean mobile = customer.getMobilePhone() != null && !customer.getMobilePhone().isBlank();
        List<String> phones = customer.getPhones();
        String phone = mobile ? customer.getMobilePhone()
            : customer.getPhone() != null ? customer.getPhone()
            : phones == null || phones.isEmpty() ? null : phones.get(phones.size() - 1);
        List<OrderDeliveryAddress> addresses = customer.getDeliveryAddresses();
        return Customer.builder().store(support.store).id(customer.getId())
            .email(customer.getEmail())
            .phone(phone)
            .fullName(customer.getName())
            .defaultAddress(addresses == null || addresses.isEmpty() ? null : ShoplineAsiaOrderMapper.address(addresses.get(0)))
            .createdAt(ShoplineAsiaSupport.instant(customer.getCreatedAt()))
            .updatedAt(ShoplineAsiaSupport.instant(customer.getUpdatedAt()))
            .extension(new ShoplineAsiaCustomer(
                mobile ? customer.getMobilePhoneCountryCallingCode() : customer.getPhoneCountryCode(),
                customer.getTags(), customer.getMemo(), customer.getIsMember(), customer.getMobilePhoneVerified(),
                customer.getMembershipTier() == null ? null : customer.getMembershipTier().getId(),
                customer.getCreditBalance(), customer.getMemberPointBalance(), customer.getIsBlacklisted(),
                customer.getLocaleCode(), customer.getRefUserId(), null))
            .build();
    }

    /** One name field: the full name, or the two parts joined by a space. */
    private static String name(String fullName, String firstName, String lastName) {
        if (fullName != null || (firstName == null && lastName == null)) {
            return fullName;
        }
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }

    private OrderDeliveryAddress address(Address address) {
        if (address.company() != null) {
            throw support.invalid("defaultAddress.company", "a SHOPLINE Asia delivery address has no company");
        }
        return OrderDeliveryAddress.builder().recipientName(address.name()).address1(address.address1())
            .address2(address.address2()).city(address.city()).state(address.province()).postcode(address.postalCode())
            .countryCode(address.countryCode()).recipientPhone(address.phone()).build();
    }
}

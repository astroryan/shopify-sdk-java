package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetACustomerResponseCustomer;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetACustomerResponseCustomerAddressesItem;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalCustomer;

/**
 * SHOPLINE global's customer as the unified one. "Get" and "list" share one generated class, "create" and
 * "update" return two more; all are read through the first, to which the others are converted.
 */
final class ShoplineGlobalCustomerMapper {

    private ShoplineGlobalCustomerMapper() {
    }

    /** @param customer the customer of any of the four operations */
    static Customer customer(ShoplineGlobalContext context, Object customer) {
        GetACustomerResponseCustomer item = context.mapper.convertValue(customer, GetACustomerResponseCustomer.class);
        return Customer.builder()
            .store(context.store)
            .id(item.getId())
            .email(ShoplineGlobalValues.text(item.getEmail()))
            .phone(ShoplineGlobalValues.text(item.getPhone()))
            .fullName(fullName(item.getFirstName(), item.getLastName()))
            .firstName(ShoplineGlobalValues.text(item.getFirstName()))
            .lastName(ShoplineGlobalValues.text(item.getLastName()))
            .defaultAddress(address(item.getDefaultAddress()))
            .createdAt(ShoplineGlobalValues.instant(item.getCreatedAt()))
            .updatedAt(ShoplineGlobalValues.instant(item.getUpdatedAt()))
            .extension(new ShoplineGlobalCustomer(ShoplineGlobalValues.text(item.getNote()),
                ShoplineGlobalValues.text(item.getTags()), item.getAcceptsMarketing(), item.getState(),
                item.getOrdersCount(), ShoplineGlobalValues.text(item.getTotalSpent()),
                ShoplineGlobalValues.text(item.getCurrency())))
            .build();
    }

    /** The first and the last name joined: SHOPLINE global has no field for the whole name. */
    static String fullName(String firstName, String lastName) {
        String first = ShoplineGlobalValues.text(firstName);
        String last = ShoplineGlobalValues.text(lastName);
        if (first == null || last == null) {
            return first != null ? first : last;
        }
        return first + " " + last;
    }

    private static Address address(GetACustomerResponseCustomerAddressesItem address) {
        if (address == null) {
            return null;
        }
        return new Address(fullName(address.getFirstName(), address.getLastName()), ShoplineGlobalValues.text(address.getCompany()),
            ShoplineGlobalValues.text(address.getAddress1()), ShoplineGlobalValues.text(address.getAddress2()),
            ShoplineGlobalValues.text(address.getCity()), ShoplineGlobalValues.text(address.getProvince()),
            ShoplineGlobalValues.text(address.getZip()), ShoplineGlobalValues.text(address.getCountryCode()),
            ShoplineGlobalValues.text(address.getPhone()));
    }
}

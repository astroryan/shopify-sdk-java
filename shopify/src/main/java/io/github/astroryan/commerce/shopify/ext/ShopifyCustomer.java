package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.CustomerExtension;
import io.github.astroryan.commerce.model.Money;

import java.util.List;

/**
 * What a Shopify customer has beyond the unified fields. On create and update a field that is null is
 * not sent; no field is required.
 *
 * @param tags           on update the list replaces the customer's tags
 * @param note           a note of the merchant about the customer
 * @param numberOfOrders read only
 * @param amountSpent    read only: the total of the customer's orders, in the shop's currency
 */
public record ShopifyCustomer(List<String> tags, String note, Long numberOfOrders, Money amountSpent)
    implements CustomerExtension {

    public ShopifyCustomer {
        tags = tags != null ? List.copyOf(tags) : null;
    }

    /** For a request: tags and a note; either may be null. */
    public static ShopifyCustomer of(List<String> tags, String note) {
        return new ShopifyCustomer(tags, note, null, null);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

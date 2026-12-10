package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.OrderExtension;

import java.util.List;

/**
 * What a Shopify order has beyond the unified fields. All of it is read only.
 *
 * @param displayFinancialStatus   Shopify's own value behind {@code Order.paymentStatus}, for example {@code EXPIRED}
 * @param displayFulfillmentStatus Shopify's own value behind {@code Order.fulfillmentStatus}, for example {@code ON_HOLD}
 * @param sourceName               the channel the order came from
 * @param presentmentCurrency      the currency the customer paid in; the unified amounts are in the shop's currency
 * @param moreLines                true when the order has more lines than {@code Order.lines} shows
 */
public record ShopifyOrder(String displayFinancialStatus, String displayFulfillmentStatus, String sourceName,
                           List<String> tags, String note, String presentmentCurrency, Boolean moreLines)
    implements OrderExtension {

    public ShopifyOrder {
        tags = tags != null ? List.copyOf(tags) : List.of();
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

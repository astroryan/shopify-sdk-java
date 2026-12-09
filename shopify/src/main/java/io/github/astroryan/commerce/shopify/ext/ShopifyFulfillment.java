package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.FulfillmentExtension;

/**
 * What a Shopify fulfillment has beyond the unified fields. All of it is read only.
 *
 * @param status        Shopify's own status, for example {@code SUCCESS} or {@code CANCELLED}
 * @param displayStatus what the carrier reports, for example {@code IN_TRANSIT}; null without tracking events
 */
public record ShopifyFulfillment(String status, String displayStatus) implements FulfillmentExtension {

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

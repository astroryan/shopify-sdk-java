package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.VariantExtension;

/**
 * What a Shopify variant has beyond the unified fields.
 *
 * @param tracked         whether Shopify tracks the inventory of the variant; on create and update null leaves
 *                        Shopify's value
 * @param inventoryItemId read only: the ID of the variant's inventory item, which the native inventory
 *                        operations take
 * @param title           read only: the option values joined, for example {@code Blue / M}
 */
public record ShopifyVariant(Boolean tracked, String inventoryItemId, String title) implements VariantExtension {

    /** For a request: the variant's inventory is tracked, or not. */
    public static ShopifyVariant tracked(boolean tracked) {
        return new ShopifyVariant(tracked, null, null);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

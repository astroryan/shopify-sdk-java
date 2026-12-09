package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.InventoryExtension;

/**
 * What Shopify inventory has beyond the unified fields.
 *
 * @param idempotencyKey  on {@code set} and {@code adjust} only: the key Shopify recognises a repeated request
 *                        by. Without it the SDK makes a new one for every call. A caller that calls again
 *                        after a failure whose outcome is unknown passes the same key, and Shopify applies
 *                        the change once
 * @param inventoryItemId read only: the ID of the inventory item, which the native inventory operations take
 */
public record ShopifyInventory(String idempotencyKey, String inventoryItemId) implements InventoryExtension {

    /** For a request: the idempotency key of this change. */
    public static ShopifyInventory idempotencyKey(String idempotencyKey) {
        return new ShopifyInventory(idempotencyKey, null);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

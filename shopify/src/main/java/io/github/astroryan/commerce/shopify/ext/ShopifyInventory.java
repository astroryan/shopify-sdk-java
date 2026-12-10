package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.InventoryExtension;

/**
 * What Shopify inventory has beyond the unified fields.
 *
 * @param idempotencyKey     on {@code set} and {@code adjust} only: the key Shopify recognises a repeated request
 *                           by. Without it the SDK makes a new one for every call. A caller that calls again
 *                           after a failure whose outcome is unknown passes the same key, and Shopify applies
 *                           the change once
 * @param inventoryItemId    read only: the ID of the inventory item, which the native inventory operations take
 * @param changeFromQuantity on {@code set} and {@code adjust} only: the quantity the caller expects at the
 *                           location before the change. Shopify compares and refuses the change when it finds
 *                           another quantity ({@code CHANGE_FROM_QUANTITY_STALE}). Null for no comparison:
 *                           Shopify requires the field on the wire either way, so the adapter then sends an
 *                           explicit {@code null}
 */
public record ShopifyInventory(String idempotencyKey, String inventoryItemId, Integer changeFromQuantity)
    implements InventoryExtension {

    /** For a request: the idempotency key of this change. */
    public static ShopifyInventory idempotencyKey(String idempotencyKey) {
        return new ShopifyInventory(idempotencyKey, null, null);
    }

    /** For a request: the quantity expected at the location before the change, which Shopify checks. */
    public static ShopifyInventory changeFromQuantity(int expected) {
        return new ShopifyInventory(null, null, expected);
    }

    /** This extension with the idempotency key of the change. */
    public ShopifyInventory withIdempotencyKey(String key) {
        return new ShopifyInventory(key, inventoryItemId, changeFromQuantity);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

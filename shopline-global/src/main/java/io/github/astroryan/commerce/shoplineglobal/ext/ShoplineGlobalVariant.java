package io.github.astroryan.commerce.shoplineglobal.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.VariantExtension;

/**
 * The fields of a SHOPLINE global variant that the unified variant does not have. On a request, a field that
 * is not set is not sent; on a variant read from the platform the extension is always present.
 *
 * @param inventoryTracker {@code inventory_tracker}: whether SHOPLINE counts the stock of the variant. The
 *                         inventory operations change the quantity of a variant either way
 * @param inventoryPolicy  {@code inventory_policy}: {@code deny} or {@code continue} (sell when out of stock)
 * @param inventoryItemId  read only: {@code inventory_item_id}, which the native inventory operations take
 */
public record ShoplineGlobalVariant(Boolean inventoryTracker, String inventoryPolicy, String inventoryItemId)
    implements VariantExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private Boolean inventoryTracker;
        private String inventoryPolicy;

        private Builder() {
        }

        public Builder inventoryTracker(Boolean inventoryTracker) {
            this.inventoryTracker = inventoryTracker;
            return this;
        }

        public Builder inventoryPolicy(String inventoryPolicy) {
            this.inventoryPolicy = inventoryPolicy;
            return this;
        }

        public ShoplineGlobalVariant build() {
            return new ShoplineGlobalVariant(inventoryTracker, inventoryPolicy, null);
        }
    }
}

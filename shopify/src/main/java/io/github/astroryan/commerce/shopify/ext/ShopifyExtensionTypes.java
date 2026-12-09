package io.github.astroryan.commerce.shopify.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ExtensionTypes;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.List;

/** Tells the SDK's mapper which class reads the {@code shopify} extension of each entity. */
public final class ShopifyExtensionTypes implements ExtensionTypes {

    @Override
    public Platform platform() {
        return Platform.SHOPIFY;
    }

    @Override
    public List<Class<? extends PlatformExtension>> types() {
        return List.of(ShopifyProduct.class, ShopifyVariant.class, ShopifyInventory.class, ShopifyOrder.class,
            ShopifyFulfillment.class, ShopifyCustomer.class);
    }
}

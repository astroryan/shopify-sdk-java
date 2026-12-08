package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;

/** A Shopify product extension that no {@link ExtensionTypes} declares, as when the module is absent. */
public record TestShopifyProduct(String productType) implements ProductExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPIFY;
    }
}

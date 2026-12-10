package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.spi.CommerceAdapter;

import java.util.UUID;
import java.util.function.Supplier;

/** The Shopify adapter for {@code Commerce.of(..)}: the unified client of a store on its Admin client. */
final class ShopifyAdapter implements CommerceAdapter {

    private final Shopify shopify;
    private final CommerceRuntime runtime;
    private final Supplier<String> idempotencyKeys;

    ShopifyAdapter(Shopify shopify, CommerceRuntime runtime) {
        this(shopify, runtime, () -> UUID.randomUUID().toString());
    }

    /** @param idempotencyKeys what makes the key of a mutation that takes one; tests give a sequence */
    ShopifyAdapter(Shopify shopify, CommerceRuntime runtime, Supplier<String> idempotencyKeys) {
        this.shopify = shopify;
        this.runtime = runtime;
        this.idempotencyKeys = idempotencyKeys;
    }

    @Override
    public Platform platform() {
        return Platform.SHOPIFY;
    }

    /**
     * No request is sent and nothing is kept here: every call makes a client on the store's shared
     * pipeline. The shop's currency, which the first write of a price reads, is kept by {@link Shopify}.
     */
    @Override
    public CommerceClient client(StoreRef store) {
        return new ShopifyCommerceClient(store, shopify, CommerceListener.extensionIgnored(runtime.listeners()), idempotencyKeys,
            shopify.shopCurrency(store));
    }
}

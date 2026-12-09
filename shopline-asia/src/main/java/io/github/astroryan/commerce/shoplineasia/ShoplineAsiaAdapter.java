package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.openapi.api.MerchantsApi.GetMerchantRequest;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.spi.StoreFactCache;
import reactor.core.publisher.Mono;

import java.time.ZoneId;

/**
 * SHOPLINE Asia's implementation of the unified API.
 *
 * <p>It keeps one thing per store: the default language and the currency, which Get Merchant
 * reports. Text is a translation object on this platform and the unified model carries one
 * string, so the adapter must know the language before it reads or writes a product, an order or
 * a carrier name. It asks with the first such operation of the store, trusts the answer for five
 * minutes ({@link StoreFactCache#STORE_CURRENCY_MAX_AGE}) and asks again with the first such
 * operation after that; a failed request is not kept, so the next operation asks again. A write
 * with a price is therefore checked against a currency that is at most five minutes old, and a
 * merchant who changes the default language is read correctly within that time. What remains: the
 * platform takes a price as a bare amount, and a currency changed inside the five minutes, or
 * between the read and the write, is not seen ({@link StoreFactCache}).
 */
final class ShoplineAsiaAdapter implements CommerceAdapter {

    private final ShoplineAsia shoplineAsia;
    private final CommerceRuntime runtime;
    private final StoreFactCache<ShoplineAsiaStoreFacts> facts;

    /** What the application configured as the stores' time zone; null when it configured none. */
    private final ZoneId timeZone;

    ShoplineAsiaAdapter(ShoplineAsia shoplineAsia, CommerceRuntime runtime, ZoneId timeZone) {
        this.shoplineAsia = shoplineAsia;
        this.runtime = runtime;
        this.timeZone = timeZone;
        this.facts = new StoreFactCache<>(runtime.clock(), StoreFactCache.STORE_CURRENCY_MAX_AGE);
    }

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }

    @Override
    public CommerceClient client(StoreRef store) {
        ShoplineAsiaOpenApi api = shoplineAsia.openApi(store);
        // An error and an empty answer are not kept
        Mono<ShoplineAsiaStoreFacts> storeFacts = facts.get(store, () -> api.merchants()
            .getMerchant(GetMerchantRequest.builder().merchantId(store.storeId()).build())
            .map(ShoplineAsiaStoreFacts::of));
        return new ShoplineAsiaCommerceClient(
            new ShoplineAsiaSupport(store, api, runtime.mapper(), CommerceListener.extensionIgnored(runtime.listeners()),
                ShoplineAsiaCommerceClient.CAPABILITIES, storeFacts),
            () -> shoplineAsia.storefrontAdmin(store), timeZone);
    }
}

package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.openapi.api.MerchantsApi.GetMerchantRequest;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SHOPLINE Asia's implementation of the unified API.
 *
 * <p>It keeps one thing per store: the default language and the currency, which Get Merchant
 * reports. Text is a translation object on this platform and the unified model carries one
 * string, so the adapter must know the language before it reads or writes a product, an order or
 * a carrier name. It asks once, with the first such operation of the store, and never again for
 * as long as the entry class lives; a failed request is not kept, so the next operation asks
 * again. A merchant who changes the default language of a store is read correctly after a restart.
 */
final class ShoplineAsiaAdapter implements CommerceAdapter {

    private final ShoplineAsia shoplineAsia;
    private final CommerceRuntime runtime;
    private final Map<StoreRef, Mono<ShoplineAsiaStoreFacts>> facts = new ConcurrentHashMap<>();

    /** What the application configured as the stores' time zone; null when it configured none. */
    private final ZoneId timeZone;

    ShoplineAsiaAdapter(ShoplineAsia shoplineAsia, CommerceRuntime runtime, ZoneId timeZone) {
        this.shoplineAsia = shoplineAsia;
        this.runtime = runtime;
        this.timeZone = timeZone;
    }

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }

    @Override
    public CommerceClient client(StoreRef store) {
        ShoplineAsiaOpenApi api = shoplineAsia.openApi(store);
        Mono<ShoplineAsiaStoreFacts> storeFacts = facts.computeIfAbsent(store, key -> Mono
            .defer(() -> api.merchants().getMerchant(GetMerchantRequest.builder().merchantId(store.storeId()).build()))
            .map(ShoplineAsiaStoreFacts::of)
            // Kept for good once read; an error and an empty answer are not kept
            .cache(read -> Duration.ofMillis(Long.MAX_VALUE), failure -> Duration.ZERO, () -> Duration.ZERO));
        return new ShoplineAsiaCommerceClient(
            new ShoplineAsiaSupport(store, api, runtime.mapper(), CommerceListener.extensionIgnored(runtime.listeners()),
                ShoplineAsiaCommerceClient.CAPABILITIES, storeFacts),
            () -> shoplineAsia.storefrontAdmin(store), timeZone);
    }
}

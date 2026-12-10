package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.spi.StoreFactCache;
import reactor.core.publisher.Mono;

import java.util.Objects;

/**
 * SHOPLINE global behind the unified API: {@code Commerce.of(shoplineGlobal.adapter())}. It works on the
 * generated Admin REST client of the entry class, so its calls share each store's throttle and token with
 * native calls. Admin GraphQL and the Storefront API are not used.
 *
 * <p>The adapter keeps one fact per store: its currency, read with the first operation that needs it
 * (products and variants; their prices have no currency of their own), trusted for five minutes
 * ({@link StoreFactCache#STORE_CURRENCY_MAX_AGE}) and read again with the first such operation after that.
 * So a write with a price is checked against a currency that is at most five minutes old. What remains:
 * SHOPLINE takes a price as a bare amount, and a currency the merchant changes inside the five minutes, or
 * between the read and the write, is not seen ({@link StoreFactCache}).
 */
final class ShoplineGlobalAdapter implements CommerceAdapter {

    private final ShoplineGlobal shoplineGlobal;
    private final CommerceRuntime runtime;
    private final StoreFactCache<String> currencies;

    /** Made by {@code ShoplineGlobal.adapter()}. */
    ShoplineGlobalAdapter(ShoplineGlobal shoplineGlobal, CommerceRuntime runtime) {
        this.shoplineGlobal = Objects.requireNonNull(shoplineGlobal, "shoplineGlobal");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.currencies = new StoreFactCache<>(runtime.clock(), StoreFactCache.STORE_CURRENCY_MAX_AGE);
    }

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }

    /** No request is sent here; a store of another platform is refused. */
    @Override
    public CommerceClient client(StoreRef store) {
        ShoplineGlobalAdminApi api = shoplineGlobal.admin(store);
        ShoplineGlobalContext context = new ShoplineGlobalContext(store, api, runtime.mapper(),
            CommerceListener.extensionIgnored(runtime.listeners()),
            currencies.get(store, () -> currency(store, api)));
        return new ShoplineGlobalCommerceClient(context, () -> shoplineGlobal.adminGraphQl(store));
    }

    // A failed read is not kept, so the next operation asks again
    private static Mono<String> currency(StoreRef store, ShoplineGlobalAdminApi api) {
        return api.store().queryStoreInformation()
            .mapNotNull(response -> response.getData() == null ? null : ShoplineGlobalValues.text(response.getData().getCurrency()))
            .switchIfEmpty(Mono.error(() -> CommerceException.builder(ErrorKind.SERVER,
                "SHOPLINE global did not name the currency of the store, which the prices of products need").store(store).build()));
    }
}

package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SHOPLINE global behind the unified API: {@code Commerce.of(shoplineGlobal.adapter())}. It works on the
 * generated Admin REST client of the entry class, so its calls share each store's throttle and token with
 * native calls. Admin GraphQL and the Storefront API are not used.
 *
 * <p>The adapter keeps one fact per store: its currency, read with the first operation that needs it
 * (products and variants; their prices have no currency of their own) and kept while the application runs.
 * A store whose currency the merchant changes needs a new {@code ShoplineGlobal}.
 */
public final class ShoplineGlobalAdapter implements CommerceAdapter {

    private static final Duration FOR_GOOD = Duration.ofMillis(Long.MAX_VALUE);

    private final ShoplineGlobal shoplineGlobal;
    private final CommerceRuntime runtime;
    private final Map<StoreRef, Mono<String>> currencies = new ConcurrentHashMap<>();

    /** Made by {@code ShoplineGlobal.adapter()}. */
    public ShoplineGlobalAdapter(ShoplineGlobal shoplineGlobal, CommerceRuntime runtime) {
        this.shoplineGlobal = Objects.requireNonNull(shoplineGlobal, "shoplineGlobal");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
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
            currencies.computeIfAbsent(store, key -> currency(key, api)));
        return new ShoplineGlobalCommerceClient(context, () -> shoplineGlobal.adminGraphQl(store));
    }

    // Kept once it is read; a failed read is not kept, so the next operation asks again
    private static Mono<String> currency(StoreRef store, ShoplineGlobalAdminApi api) {
        return api.store().queryStoreInformation()
            .mapNotNull(response -> response.getData() == null ? null : ShoplineGlobalValues.text(response.getData().getCurrency()))
            .switchIfEmpty(Mono.error(() -> CommerceException.builder(ErrorKind.SERVER,
                "SHOPLINE global did not name the currency of the store, which the prices of products need").store(store).build()))
            .cache(currency -> FOR_GOOD, failure -> Duration.ZERO, () -> Duration.ZERO);
    }
}

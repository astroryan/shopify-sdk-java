package io.github.astroryan.commerce.shoplineglobal.http;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.http.LeakyBucketThrottle;

import java.util.function.LongSupplier;

/**
 * The Admin REST limit of one store: a leaky bucket of 40 that drains at 4 requests per second, counted
 * per app and store (the page "Rate limiting"). SHOPLINE sends no header about the bucket, so the client
 * counts by itself and nothing corrects it; a 429 is sent again by the retry rule.
 */
public final class ShoplineGlobalThrottle extends LeakyBucketThrottle {

    public static final int BURST = 40;
    public static final int REQUESTS_PER_SECOND = 4;

    public ShoplineGlobalThrottle(StoreRef store) {
        this(store, System::nanoTime);
    }

    /** @param nanoTime the clock the bucket counts on; a test passes the clock of its virtual time */
    ShoplineGlobalThrottle(StoreRef store, LongSupplier nanoTime) {
        super("shopline-global:" + store.storeId(), BURST, REQUESTS_PER_SECOND, DEFAULT_MAX_WAIT, nanoTime);
    }
}

package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.spi.StoreFactCache;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.util.List;

/**
 * Cafe24 for {@code Commerce.of(..)}. It keeps, per mall, the shops read for their currencies; the
 * adapters of one {@link Cafe24} object for different shops share what was read. The shops are
 * trusted for five minutes ({@link StoreFactCache#STORE_CURRENCY_MAX_AGE}) and read again with the
 * first operation that needs them after that, so a write with a price is checked against a currency
 * that is at most five minutes old. What remains: Cafe24 takes a price as a bare amount, and a
 * currency changed inside the five minutes, or between the read and the write, is not seen
 * ({@link StoreFactCache}).
 */
final class Cafe24Adapter implements CommerceAdapter {

    private final Cafe24 cafe24;
    private final CommerceRuntime runtime;
    private final Clock clock;
    /** The shop its clients are bound to; null for Cafe24's default, shop 1. */
    private final Integer shopNo;
    private final StoreFactCache<List<Cafe24Views.Shop>> shops;

    Cafe24Adapter(Cafe24 cafe24, CommerceRuntime runtime, Clock clock) {
        this(cafe24, runtime, clock, null, new StoreFactCache<>(runtime.clock(), StoreFactCache.STORE_CURRENCY_MAX_AGE));
    }

    private Cafe24Adapter(Cafe24 cafe24, CommerceRuntime runtime, Clock clock, Integer shopNo,
                          StoreFactCache<List<Cafe24Views.Shop>> shops) {
        this.cafe24 = cafe24;
        this.runtime = runtime;
        this.clock = clock;
        this.shopNo = shopNo;
        this.shops = shops;
    }

    /** An adapter whose clients work on one shop of a mall. */
    Cafe24Adapter forShop(int shopNo) {
        if (shopNo < 1) {
            throw new IllegalArgumentException("A Cafe24 shop number starts at 1: " + shopNo);
        }
        return new Cafe24Adapter(cafe24, runtime, clock, shopNo, shops);
    }

    @Override
    public Platform platform() {
        return Platform.CAFE24;
    }

    @Override
    public CommerceClient client(StoreRef store) {
        Cafe24AdminApi api = cafe24.admin(store);
        // Read on first use, trusted for five minutes, then read again; a failed read is not kept
        Mono<List<Cafe24Views.Shop>> ofStore = shops.get(store, () -> Cafe24CommerceClient
            .shops(api, new Cafe24Mapping(store, runtime.mapper())));
        return new Cafe24CommerceClient(store, api, runtime, ofStore, clock, shopNo, cafe24.app().ordersSince());
    }
}

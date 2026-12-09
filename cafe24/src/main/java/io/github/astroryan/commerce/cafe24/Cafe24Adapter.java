package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cafe24 for {@code Commerce.of(..)}. It keeps, per mall, the shops read for their currencies; the
 * adapters of one {@link Cafe24} object for different shops share what was read.
 */
final class Cafe24Adapter implements CommerceAdapter {

    private static final Duration FOR_GOOD = Duration.ofMillis(Long.MAX_VALUE);

    private final Cafe24 cafe24;
    private final CommerceRuntime runtime;
    private final Clock clock;
    /** The shop its clients are bound to; null for Cafe24's default, shop 1. */
    private final Integer shopNo;
    private final Map<StoreRef, Mono<List<Cafe24Views.Shop>>> shops;

    Cafe24Adapter(Cafe24 cafe24, CommerceRuntime runtime, Clock clock) {
        this(cafe24, runtime, clock, null, new ConcurrentHashMap<>());
    }

    private Cafe24Adapter(Cafe24 cafe24, CommerceRuntime runtime, Clock clock, Integer shopNo,
                          Map<StoreRef, Mono<List<Cafe24Views.Shop>>> shops) {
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
        // Read on first use and kept; a failed read is not kept
        Mono<List<Cafe24Views.Shop>> ofStore = shops.computeIfAbsent(store, mall -> Cafe24CommerceClient
            .shops(api, new Cafe24Mapping(mall, runtime.mapper())).cache(read -> FOR_GOOD, failure -> Duration.ZERO, () -> Duration.ZERO));
        return new Cafe24CommerceClient(store, api, runtime, ofStore, clock, shopNo, cafe24.app().ordersSince());
    }
}

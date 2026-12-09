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

/** Cafe24 for {@code Commerce.of(..)}. It keeps, per mall, the shops read for their currencies. */
final class Cafe24Adapter implements CommerceAdapter {

    private static final Duration FOR_GOOD = Duration.ofMillis(Long.MAX_VALUE);

    private final Cafe24 cafe24;
    private final CommerceRuntime runtime;
    private final Clock clock;
    private final Map<StoreRef, Mono<List<Cafe24Views.Shop>>> shops = new ConcurrentHashMap<>();

    Cafe24Adapter(Cafe24 cafe24, CommerceRuntime runtime, Clock clock) {
        this.cafe24 = cafe24;
        this.runtime = runtime;
        this.clock = clock;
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
        return new Cafe24CommerceClient(store, api, runtime, ofStore, clock);
    }
}
